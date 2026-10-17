package com.astra.service;

import com.astra.dto.CreateSatelliteRequest;
import com.astra.model.OrbitAltitudeType;
import com.astra.model.OrbitPathType;
import com.astra.model.Satellite;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.SatelliteRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class SatelliteService {
    private static final double EARTH_EQUATORIAL_RADIUS_METERS = 6_378_137.0;

    private final SatelliteRepository satelliteRepository;
    private final ContactWindowRepository contactWindowRepository;
    private final OrbitalSimulationService orbitalSimulationService;
    private final ApplicationEventPublisher eventPublisher;

    public SatelliteService(SatelliteRepository satelliteRepository, ContactWindowRepository contactWindowRepository,
            OrbitalSimulationService orbitalSimulationService, ApplicationEventPublisher eventPublisher) {
        this.satelliteRepository = satelliteRepository;
        this.contactWindowRepository = contactWindowRepository;
        this.orbitalSimulationService = orbitalSimulationService;
        this.eventPublisher = eventPublisher;
    }

    public List<Satellite> getAllSatellites() {
        return satelliteRepository.findAll();
    }

    public Optional<Satellite> getSatelliteById(Long id) {
        return satelliteRepository.findById(id);
    }

    @Transactional
    public Satellite createSatellite(CreateSatelliteRequest request) {
        Satellite satellite = toSatellite(request);
        Satellite savedSatellite = satelliteRepository.save(satellite);

        orbitalSimulationService.initializeSatellite(savedSatellite); // uses OreKit to set initial geodetic position and velocity and then run simulation

        Satellite initializedSatellite = satelliteRepository.save(satellite);
        eventPublisher.publishEvent(new PassPredictionRefreshRequested());
        return initializedSatellite;
    }

    private Satellite toSatellite(CreateSatelliteRequest request) {
        if (request.getOrbitAltitudeType() == null || request.getOrbitPathType() == null) {
            throw badRequest("orbitAltitudeType and orbitPathType are required");
        }

        Double batteryLevel = request.getBatteryLevel();
        if (batteryLevel != null
                && (!Double.isFinite(batteryLevel) || batteryLevel < 1.0 || batteryLevel > 100.0)) {
            throw badRequest("batteryLevel must be between 1 and 100 inclusive");
        }

        Satellite satellite = new Satellite();
        satellite.setName(request.getName());
        satellite.setMass(request.getMass());
        satellite.setBatteryLevel(batteryLevel);
        satellite.setOrbitAltitudeType(request.getOrbitAltitudeType());
        satellite.setOrbitPathType(request.getOrbitPathType());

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
            addIfMissing(missingPathParameters, request.getRaan(), "raan");
            addIfMissing(missingPathParameters, request.getMeanAnomaly(), "meanAnomaly");
        } else {
            rejectCustom(request.isEccentricityProvided(), "eccentricity", "orbitPathType");
            rejectCustom(request.isInclinationProvided(), "inclination", "orbitPathType");
            rejectCustom(request.isArgumentOfPerigeeProvided(), "argumentOfPerigee", "orbitPathType");
            rejectCustom(request.isRaanProvided(), "raan", "orbitPathType");
            rejectCustom(request.isMeanAnomalyProvided(), "meanAnomaly", "orbitPathType");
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
            satellite.setRaan(request.getRaan());
            satellite.setMeanAnomaly(request.getMeanAnomaly());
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
            validateRange(request.getRaan(), 0.0, 360.0, false, "raan", "[0, 360) degrees", invalidParameters);
            validateRange(request.getMeanAnomaly(), 0.0, 360.0, false, "meanAnomaly", "[0, 360) degrees", invalidParameters);
        }

        if ((request.getOrbitAltitudeType() == OrbitAltitudeType.CUSTOM
                || request.getOrbitPathType() == OrbitPathType.CUSTOM)
                && Double.isFinite(satellite.getSemiMajorAxis())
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
        satellite.setRaan(0.0);
        satellite.setMeanAnomaly(0.0);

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

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    public Optional<Satellite> updateSatellite(
            Long id,
            Satellite updatedSatellite) {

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

        contactWindowRepository.deleteBySatelliteId(id);
        satelliteRepository.deleteById(id);
        orbitalSimulationService.removeSatellite(id);
        eventPublisher.publishEvent(new PassPredictionRefreshRequested());

        return true;
    }
}