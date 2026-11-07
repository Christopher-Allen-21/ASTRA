package com.astra.service;

import com.astra.model.GroundStation;
import com.astra.model.SimulationMode;
import com.astra.model.SimulationSession;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.GroundStationRepository;
import com.astra.repository.SatelliteRepository;
import com.astra.repository.ScenarioRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class GroundStationService {

    private final GroundStationRepository groundStationRepository;
    private final ContactWindowRepository contactWindowRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final SatelliteRepository satelliteRepository;
    private final ScenarioRepository scenarioRepository;

    public GroundStationService(GroundStationRepository groundStationRepository,
            ContactWindowRepository contactWindowRepository, ApplicationEventPublisher eventPublisher,
            SatelliteRepository satelliteRepository, ScenarioRepository scenarioRepository) {
        this.groundStationRepository = groundStationRepository;
        this.contactWindowRepository = contactWindowRepository;
        this.eventPublisher = eventPublisher;
        this.satelliteRepository = satelliteRepository;
        this.scenarioRepository = scenarioRepository;
    }

    public List<GroundStation> getAllGroundStations(UUID userId, UUID simulationSessionId) {
        if (userId == null && simulationSessionId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "userId or simulationSessionId is required");
        }
        return groundStationRepository.findByUserIdOrSimulationSessionId(userId, simulationSessionId);
    }

    public List<GroundStation> getGroundStationsForSimulationSession(SimulationSession simulationSession) {
        if (simulationSession == null) {
            throw new IllegalArgumentException("simulationSession is required");
        }
        List<GroundStation> stations = new ArrayList<>(
                groundStationRepository.findBySimulationSessionId(simulationSession.getId()));
        if (simulationSession.getMode() == SimulationMode.SCENARIO) {
            stations.addAll(groundStationRepository.findBySimulationSessionIsNull());
        }
        return stations;
    }

    public Optional<GroundStation> getGroundStationById(Long id) {
        return groundStationRepository.findById(id);
    }

    @Transactional
    public GroundStation createGroundStation(GroundStation groundStation) {
        return createGroundStation(groundStation, null);
    }

    @Transactional
    public GroundStation createGroundStation(GroundStation groundStation, SimulationSession simulationSession) {
        groundStation.setName(validateUniqueName(groundStation.getName(), null, simulationSession));
        groundStation.setSimulationSession(simulationSession);
        GroundStation createdGroundStation = groundStationRepository.save(groundStation);
        UUID sessionId = createdGroundStation.getSimulationSession() == null
                ? null
                : createdGroundStation.getSimulationSession().getId();
        eventPublisher.publishEvent(new PassPredictionRefreshRequested(sessionId));
        return createdGroundStation;
    }

    public Optional<GroundStation> updateGroundStation(
            Long id,
            GroundStation updatedGroundStation) {

        return groundStationRepository.findById(id)
                .map(groundStation -> {

                    groundStation.setName(validateUniqueName(
                            updatedGroundStation.getName(), id, groundStation.getSimulationSession()));
                    groundStation.setLatitude(updatedGroundStation.getLatitude());
                    groundStation.setLongitude(updatedGroundStation.getLongitude());
                    groundStation.setAltitude(updatedGroundStation.getAltitude());

                    return groundStationRepository.save(groundStation);
                });
    }

    // Satellites choose their launch site by ground station name, so names must be unique (ignoring case)
    private String validateUniqueName(String name, Long idBeingUpdated, SimulationSession simulationSession) {
        if (name == null || name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "name is required");
        }
        
        String trimmedName = name.trim();
        boolean nameTaken = groundStationRepository.findByNameIgnoreCase(trimmedName).stream()
                .anyMatch(existing -> !Objects.equals(existing.getId(), idBeingUpdated)
                        && isNameInScope(existing, simulationSession));
        
        if (nameTaken) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A ground station named '" + trimmedName + "' already exists");
        }
        return trimmedName;
    }

    private boolean isNameInScope(GroundStation existing, SimulationSession simulationSession) {
        if (simulationSession == null) {
            return true;
        }

        SimulationSession existingSession = existing.getSimulationSession();
        if (simulationSession.getMode() == SimulationMode.FREE_PLAY) {
            return existingSession != null && simulationSession.getId().equals(existingSession.getId());
        }

        return existingSession == null || simulationSession.getId().equals(existingSession.getId());
    }

    @Transactional
    public boolean deleteGroundStation(Long id) {

        Optional<GroundStation> groundStation = groundStationRepository.findById(id);
        if (groundStation.isEmpty()) {
            return false;
        }

        if (satelliteRepository.existsByLaunchSiteId(id) || scenarioRepository.existsByLaunchSiteId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ground station '" + groundStation.get().getName() + "' is the launch site of a satellite or scenario. Skipping deletion.");
        }

        UUID sessionId = groundStation.get().getSimulationSession() == null
                ? null
                : groundStation.get().getSimulationSession().getId();
        contactWindowRepository.deleteByGroundStationId(id);
        groundStationRepository.deleteById(id);
        eventPublisher.publishEvent(new PassPredictionRefreshRequested(sessionId));

        return true;
    }
}