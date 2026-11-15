package com.astra.service;

import com.astra.dto.CreateSatelliteRequest;
import com.astra.model.GroundStation;
import com.astra.model.OrbitAltitudeType;
import com.astra.model.OrbitPathType;
import com.astra.model.Satellite;
import com.astra.model.Scenario;
import com.astra.model.SimulationMode;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.GroundStationRepository;
import com.astra.repository.SatelliteRepository;
import com.astra.repository.ScenarioRepository;
import com.astra.service.scenario.ScenarioEngine;
import com.astra.model.SimulationSession;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class SatelliteService {
    private static final double EARTH_EQUATORIAL_RADIUS_METERS = 6_378_137.0;

    private final SatelliteRepository satelliteRepository;
    private final ContactWindowRepository contactWindowRepository;
    private final OrbitalSimulationService orbitalSimulationService;
    private final ApplicationEventPublisher eventPublisher;
    private final GroundStationRepository groundStationRepository;
    private final ScenarioRepository scenarioRepository;
    private final ScenarioEngine scenarioEngine;

    public SatelliteService(SatelliteRepository satelliteRepository, ContactWindowRepository contactWindowRepository,
            OrbitalSimulationService orbitalSimulationService, ApplicationEventPublisher eventPublisher,
            GroundStationRepository groundStationRepository, ScenarioRepository scenarioRepository,
            ScenarioEngine scenarioEngine) {
        this.satelliteRepository = satelliteRepository;
        this.contactWindowRepository = contactWindowRepository;
        this.orbitalSimulationService = orbitalSimulationService;
        this.eventPublisher = eventPublisher;
        this.groundStationRepository = groundStationRepository;
        this.scenarioRepository = scenarioRepository;
        this.scenarioEngine = scenarioEngine;
    }

    public List<Satellite> getAllSatellites(UUID userId, UUID simulationSessionId) {
        if (userId == null && simulationSessionId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "userId or simulationSessionId is required");
        }
        return satelliteRepository.findByUserIdOrSimulationSessionId(userId, simulationSessionId);
    }

    public List<Satellite> getSatellitesForSimulationSession(SimulationSession simulationSession) {
        if (simulationSession == null) {
            throw new IllegalArgumentException("simulationSession is required");
        }
        return satelliteRepository.findBySimulationSession_Id(simulationSession.getId());
    }

    public Optional<Satellite> getSatelliteById(Long id) {
        return satelliteRepository.findById(id);
    }

    @Transactional
    public Satellite createSatellite(CreateSatelliteRequest request) {
        return createSatellite(request, null);
    }

    @Transactional
    public Satellite createSatellite(CreateSatelliteRequest request, SimulationSession simulationSession) {
        Satellite satellite = toSatellite(request, simulationSession);
        satellite.setSimulationSession(simulationSession);
        Scenario scenario = findScenario(request, satellite.getLaunchSite());

        try {
            orbitalSimulationService.placeAboveLaunchSite(satellite, satellite.getLaunchSite()); // sets RAAN and mean anomaly
        } catch (IllegalArgumentException exception) {
            throw badRequest(exception.getMessage());
        }

        Satellite savedSatellite = satelliteRepository.save(satellite);

        orbitalSimulationService.initializeSatellite(savedSatellite); // uses OreKit to set initial geodetic position and velocity and then run simulation
        orbitalSimulationService.beginLaunchAscent(savedSatellite, savedSatellite.getLaunchSite()); // starts on the pad and climbs to orbit

        Satellite initializedSatellite = satelliteRepository.save(satellite);
        if (scenario != null) {
            scenarioEngine.startMission(initializedSatellite, scenario);
        }
        UUID sessionId = initializedSatellite.getSimulationSession() == null
                ? null
                : initializedSatellite.getSimulationSession().getId();
        eventPublisher.publishEvent(new PassPredictionRefreshRequested(sessionId));
        return initializedSatellite;
    }

    private Scenario findScenario(CreateSatelliteRequest request, GroundStation launchSite) {
        if (request.getScenarioId() == null) {
            return null;
        }
        Scenario scenario = scenarioRepository.findById(request.getScenarioId())
                .orElseThrow(() -> badRequest("scenarioId " + request.getScenarioId() + " does not exist"));
        GroundStation requiredSite = scenario.getLaunchSite();
        if (requiredSite != null && !requiredSite.getId().equals(launchSite.getId())) {
            throw badRequest("Scenario '" + scenario.getName() + "' must launch from " + requiredSite.getName());
        }
        return scenario;
    }

    // Users pick the launch site by ground station name, so the name has to identify exactly one station
    private GroundStation findLaunchSite(String name, SimulationSession simulationSession) {
        if (name == null || name.isBlank()) {
            throw badRequest("launchSite is required");
        }
        List<GroundStation> matches = groundStationRepository.findByNameIgnoreCase(name.trim());
        if (simulationSession != null && simulationSession.getMode() == SimulationMode.FREE_PLAY) {
            matches = matches.stream()
                    .filter(station -> station.getSimulationSession() != null
                            && simulationSession.getId().equals(station.getSimulationSession().getId()))
                    .toList();
        } else if (simulationSession != null) {
            // Scenario mode sees the shared scenario stations plus its own, never other sessions' copies
            matches = matches.stream()
                    .filter(station -> station.getSimulationSession() == null
                            || simulationSession.getId().equals(station.getSimulationSession().getId()))
                    .toList();
        }
        if (matches.isEmpty()) {
            throw badRequest("launchSite '" + name.trim() + "' is not an existing ground station");
        }
        if (matches.size() > 1) {
            throw badRequest("launchSite '" + name.trim() + "' matches " + matches.size()
                    + " ground stations; rename them so the launch site is unambiguous");
        }
        return matches.get(0);
    }

    private Satellite toSatellite(CreateSatelliteRequest request, SimulationSession simulationSession) {
        if (request.getOrbitAltitudeType() == null || request.getOrbitPathType() == null) {
            throw badRequest("orbitAltitudeType and orbitPathType are required");
        }

        GroundStation launchSite = findLaunchSite(request.getLaunchSite(), simulationSession);

        // The launch site determines where the satellite starts, so these can't be chosen independently
        rejectLaunchSiteDerived(request.isRaanProvided(), "raan");
        rejectLaunchSiteDerived(request.isMeanAnomalyProvided(), "meanAnomaly");

        Double batteryLevel = request.getBatteryLevel();
        if (batteryLevel != null
                && (!Double.isFinite(batteryLevel) || batteryLevel < 1.0 || batteryLevel > 100.0)) {
            throw badRequest("batteryLevel must be between 1 and 100 inclusive");
        }

        Satellite satellite = new Satellite();
        satellite.setName(request.getName());
        satellite.setMass(request.getMass());
        if (request.getMass() != null && Double.isFinite(request.getMass()) && request.getMass() > 0.0) {
            satellite.setPayloadMass(request.getMass() * 0.1);
        }
        satellite.setBatteryLevel(batteryLevel);
        satellite.setOrbitAltitudeType(request.getOrbitAltitudeType());
        satellite.setOrbitPathType(request.getOrbitPathType());
        satellite.setLaunchSite(launchSite);

        List<String> missingAltitudeParameters = new ArrayList<>();
        List<String> missingPathParameters = new ArrayList<>();
        if (request.getOrbitAltitudeType() == OrbitAltitudeType.CUSTOM) {
            if (request.getSemiMajorAxis() == null) {
            missingAltitudeParameters.add("semiMajorAxis");
            } else {
                satellite.setSemiMajorAxis(request.getSemiMajorAxis());
            }
        } else {
            rejectCustom(request.isSemiMajorAxisProvided(), "semiMajorAxis", "orbitAltitudeType");
            satellite.setSemiMajorAxis(EARTH_EQUATORIAL_RADIUS_METERS + standardAltitude(request.getOrbitAltitudeType()));
        }

        if (request.getOrbitPathType() == OrbitPathType.CUSTOM) {
            addIfMissing(missingPathParameters, request.getEccentricity(), "eccentricity");
            addIfMissing(missingPathParameters, request.getInclination(), "inclination");
            addIfMissing(missingPathParameters, request.getArgumentOfPerigee(), "argumentOfPerigee");
        } else {
            rejectCustom(request.isEccentricityProvided(), "eccentricity", "orbitPathType");
            rejectCustom(request.isInclinationProvided(), "inclination", "orbitPathType");
            rejectCustom(request.isArgumentOfPerigeeProvided(), "argumentOfPerigee", "orbitPathType");
            applyStandardPath(satellite, request.getOrbitPathType());
        }

        if (!missingAltitudeParameters.isEmpty() || !missingPathParameters.isEmpty()) {
            List<String> missingGroups = new ArrayList<>();
            if (!missingAltitudeParameters.isEmpty()) {
                missingGroups.add("orbitAltitudeType=CUSTOM requires ["
                        + String.join(", ", missingAltitudeParameters) + "]");
            }
            if (!missingPathParameters.isEmpty()) {
                missingGroups.add("orbitPathType=CUSTOM requires ["
                        + String.join(", ", missingPathParameters) + "]");
            }
            throw badRequest("Missing required parameters: " + String.join("; ", missingGroups));
        }

        if (request.getOrbitPathType() == OrbitPathType.CUSTOM) {
            satellite.setEccentricity(request.getEccentricity());
            satellite.setInclination(request.getInclination());
            satellite.setArgumentOfPerigee(request.getArgumentOfPerigee());
        }

        validateCustomOrbitalElements(satellite, request);

        return satellite;
    }

    private void validateCustomOrbitalElements(Satellite satellite, CreateSatelliteRequest request) {
        List<String> invalidParameters = new ArrayList<>();

        if (request.getOrbitAltitudeType() == OrbitAltitudeType.CUSTOM) {
            validateGreaterThan(request.getSemiMajorAxis(), EARTH_EQUATORIAL_RADIUS_METERS,
                    "semiMajorAxis", "Earth's equatorial radius (6,378,137 meters)", invalidParameters);
        }

        if (request.getOrbitPathType() == OrbitPathType.CUSTOM) {
            validateRange(request.getEccentricity(), 0.0, 1.0, false, "eccentricity", "[0, 1)", invalidParameters);
            validateRange(request.getInclination(), 0.0, 180.0, true, "inclination", "[0, 180] degrees", invalidParameters);
            validateRange(request.getArgumentOfPerigee(), 0.0, 360.0, false, "argumentOfPerigee", "[0, 360) degrees", invalidParameters);
        }

        if (Double.isFinite(satellite.getSemiMajorAxis())
                && satellite.getSemiMajorAxis() > EARTH_EQUATORIAL_RADIUS_METERS
                && Double.isFinite(satellite.getEccentricity())
                && satellite.getEccentricity() >= 0.0
                && satellite.getEccentricity() < 1.0
                && satellite.getSemiMajorAxis() * (1.0 - satellite.getEccentricity()) <= EARTH_EQUATORIAL_RADIUS_METERS) {
            invalidParameters.add("semiMajorAxis and eccentricity must place the orbit perigee above Earth's equatorial radius (6,378,137 meters)");
        }

        if (!invalidParameters.isEmpty()) {
            throw badRequest("Invalid custom orbit parameters: " + String.join("; ", invalidParameters));
        }
    }

    private void validateGreaterThan(Double value, double minimum, String field, String minimumDescription,
            List<String> invalidParameters) {
        if (!Double.isFinite(value) || value <= minimum) {
            invalidParameters.add(field + " must be finite and greater than " + minimumDescription);
        }
    }

    private void validateRange(Double value, double minimum, double maximum, boolean inclusiveMaximum,
            String field, String range, List<String> invalidParameters) {
        boolean outsideRange = !Double.isFinite(value)
                || value < minimum
                || (inclusiveMaximum ? value > maximum : value >= maximum);
        if (outsideRange) {
            invalidParameters.add(field + " must be finite and in the range " + range);
        }
    }

    private double standardAltitude(OrbitAltitudeType type) {
        return switch (type) {
            case LEO -> 500_000.0;
            case MEO -> 20_000_000.0;
            case GEO -> 35_786_000.0;
            case ABOVE_GEO -> 40_000_000.0;
            case CUSTOM -> throw new IllegalStateException("Custom altitude must be supplied");
        };
    }

    private void applyStandardPath(Satellite satellite, OrbitPathType type) {
        satellite.setArgumentOfPerigee(0.0);

        switch (type) {
            case EQUATORIAL -> {
                satellite.setEccentricity(0.0);
                satellite.setInclination(0.0);
            }
            case INCLINED -> {
                satellite.setEccentricity(0.0);
                satellite.setInclination(45.0);
            }
            case POLAR -> {
                satellite.setEccentricity(0.0);
                satellite.setInclination(90.0);
            }
            case SUN_SYNCHRONOUS -> {
                satellite.setEccentricity(0.0);
                satellite.setInclination(98.6);
            }
            case HIGHLY_ELLIPTICAL -> {
                satellite.setEccentricity(0.7);
                satellite.setInclination(63.4);
                satellite.setArgumentOfPerigee(270.0);
            }
            case CUSTOM -> throw new IllegalStateException("Custom path elements must be supplied");
        }
    }

    private void addIfMissing(List<String> missingParameters, Double value, String field) {
        if (value == null) {
            missingParameters.add(field);
        }
    }

    private void rejectCustom(boolean wasProvided, String field, String typeField) {
        if (wasProvided) {
            throw badRequest(field + " may only be supplied when " + typeField + " is CUSTOM");
        }
    }

    private void rejectLaunchSiteDerived(boolean wasProvided, String field) {
        if (wasProvided) {
            throw badRequest(field + " is determined by the launch site and may not be supplied");
        }
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    public Optional<Satellite> updateSatellite(Long id, Satellite updatedSatellite) {

        return satelliteRepository.findById(id)
                .map(satellite -> {
                    satellite.setName(updatedSatellite.getName());
                    satellite.setMass(updatedSatellite.getMass());
                    satellite.setAltitude(updatedSatellite.getAltitude());
                    satellite.setVelocity(updatedSatellite.getVelocity());

                    return satelliteRepository.save(satellite);
                });
    }

    @Transactional
    public boolean deleteSatellite(Long id) {
        if (!satelliteRepository.existsById(id)) {
            return false;
        }

        UUID sessionId = satelliteRepository.findById(id)
                .map(Satellite::getSimulationSession)
                .map(SimulationSession::getId)
                .orElse(null);
        contactWindowRepository.deleteBySatelliteId(id);
        scenarioEngine.removeMission(id);
        satelliteRepository.deleteById(id);
        orbitalSimulationService.removeSatellite(id);
        eventPublisher.publishEvent(new PassPredictionRefreshRequested(sessionId));

        return true;
    }
}