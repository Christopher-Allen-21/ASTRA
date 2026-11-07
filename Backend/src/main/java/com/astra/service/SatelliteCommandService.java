package com.astra.service;

import com.astra.model.Satellite;
import com.astra.repository.SatelliteRepository;
import com.astra.service.scenario.MissionAction;
import com.astra.service.scenario.ScenarioEngine;
import org.orekit.utils.Constants;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class SatelliteCommandService {

    private final SatelliteRepository satelliteRepository;
    private final ScenarioEngine scenarioEngine;
    private final OrbitalSimulationService orbitalSimulationService;
    private final ApplicationEventPublisher eventPublisher;

    public SatelliteCommandService(
            SatelliteRepository satelliteRepository,
            ScenarioEngine scenarioEngine,
            OrbitalSimulationService orbitalSimulationService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.satelliteRepository = satelliteRepository;
        this.scenarioEngine = scenarioEngine;
        this.orbitalSimulationService = orbitalSimulationService;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Helper that ensures the satellite belongs to the active user's SimulationSession.
     */
    private Optional<Satellite> findSatelliteInSession(Long satelliteId, UUID sessionId) {
        return satelliteRepository.findById(satelliteId)
                .filter(sat -> sat.getSimulationSession() != null
                        && sat.getSimulationSession().getId().equals(sessionId));
    }

    public Optional<Satellite> changeAltitude(UUID sessionId, Long satelliteId, Double altitudeMeters) {
        return findSatelliteInSession(satelliteId, sessionId)
                .map(satellite -> {
                    satellite.setAltitude(altitudeMeters);
                    // Update semi-major axis so the Orekit propagator doesn't overwrite the new altitude on the next tick
                    satellite.setSemiMajorAxis(Constants.WGS84_EARTH_EQUATORIAL_RADIUS + altitudeMeters);
                    Satellite saved = satelliteRepository.save(satellite);

                    // Rebuild the propagator at the new altitude and refresh pass predictions for this session
                    orbitalSimulationService.initializeSatellite(saved);
                    eventPublisher.publishEvent(new PassPredictionRefreshRequested(sessionId));
                    return saved;
                });
    }

    public Optional<Satellite> changeSpeed(UUID sessionId, Long satelliteId, Double velocity) {
        return findSatelliteInSession(satelliteId, sessionId)
                .map(satellite -> {
                    satellite.setVelocity(velocity);
                    return satelliteRepository.save(satellite);
                });
    }

    public Optional<Satellite> changePosition(UUID sessionId, Long satelliteId, Double latitude, Double longitude) {
        return findSatelliteInSession(satelliteId, sessionId)
                .map(satellite -> {
                    satellite.setLatitude(latitude);
                    satellite.setLongitude(longitude);
                    return satelliteRepository.save(satellite);
                });
    }

    public Optional<Satellite> changeBatteryLevel(UUID sessionId, Long satelliteId, Double batteryLevel) {
        return findSatelliteInSession(satelliteId, sessionId)
                .map(satellite -> {
                    satellite.setBatteryLevel(batteryLevel);
                    return satelliteRepository.save(satellite);
                });
    }

    public Optional<Satellite> changeTemperature(UUID sessionId, Long satelliteId, Double temperature) {
        return findSatelliteInSession(satelliteId, sessionId)
                .map(satellite -> {
                    satellite.setTemperature(temperature);
                    return satelliteRepository.save(satellite);
                });
    }

    public Optional<Satellite> deployPayload(UUID sessionId, Long satelliteId) {
        return findSatelliteInSession(satelliteId, sessionId)
                .map(satellite -> {
                    if (Boolean.TRUE.equals(satellite.getPayloadDeployed())) {
                        return satellite;
                    }
                    orbitalSimulationService.releasePayload(satellite);
                    Satellite saved = satelliteRepository.save(satellite);
                    scenarioEngine.onAction(saved, MissionAction.PAYLOAD_DEPLOYED);
                    return saved;
                });
    }

    public Optional<Satellite> toggleSolarPanels(UUID sessionId, Long satelliteId) {
        return findSatelliteInSession(satelliteId, sessionId)
                .map(satellite -> {
                    satellite.setSolarPanelsDeployed(!Boolean.TRUE.equals(satellite.getSolarPanelsDeployed()));
                    orbitalSimulationService.reconfigureSolarPanels(satellite);
                    Satellite saved = satelliteRepository.save(satellite);
                    scenarioEngine.onAction(saved, MissionAction.SOLAR_PANELS_TOGGLED);
                    return saved;
                });
    }
}