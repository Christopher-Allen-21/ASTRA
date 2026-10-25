package com.astra.service;

import com.astra.model.GroundStation;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.GroundStationRepository;
import com.astra.repository.SatelliteRepository;
import com.astra.repository.ScenarioRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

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

    public List<GroundStation> getAllGroundStations() {
        return groundStationRepository.findAll();
    }

    public Optional<GroundStation> getGroundStationById(Long id) {
        return groundStationRepository.findById(id);
    }

    @Transactional
    public GroundStation createGroundStation(GroundStation groundStation) {
        groundStation.setName(validateUniqueName(groundStation.getName(), null));
        GroundStation createdGroundStation = groundStationRepository.save(groundStation);
        eventPublisher.publishEvent(new PassPredictionRefreshRequested());
        return createdGroundStation;
    }

    public Optional<GroundStation> updateGroundStation(
            Long id,
            GroundStation updatedGroundStation) {

        return groundStationRepository.findById(id)
                .map(groundStation -> {

                    groundStation.setName(validateUniqueName(updatedGroundStation.getName(), id));
                    groundStation.setLatitude(updatedGroundStation.getLatitude());
                    groundStation.setLongitude(updatedGroundStation.getLongitude());
                    groundStation.setAltitude(updatedGroundStation.getAltitude());

                    return groundStationRepository.save(groundStation);
                });
    }

    // Satellites choose their launch site by ground station name, so names must be unique (ignoring case)
    private String validateUniqueName(String name, Long idBeingUpdated) {
        if (name == null || name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "name is required");
        }
        
        String trimmedName = name.trim();
        boolean nameTaken = groundStationRepository.findByNameIgnoreCase(trimmedName).stream()
                .anyMatch(existing -> !existing.getId().equals(idBeingUpdated));
        
        if (nameTaken) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A ground station named '" + trimmedName + "' already exists");
        }
        return trimmedName;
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

        contactWindowRepository.deleteByGroundStationId(id);
        groundStationRepository.deleteById(id);
        eventPublisher.publishEvent(new PassPredictionRefreshRequested());

        return true;
    }
}