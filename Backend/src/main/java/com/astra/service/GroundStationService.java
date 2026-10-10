package com.astra.service;

import com.astra.model.GroundStation;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.GroundStationRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class GroundStationService {

    private final GroundStationRepository groundStationRepository;
    private final ContactWindowRepository contactWindowRepository;
    private final ApplicationEventPublisher eventPublisher;

    public GroundStationService(GroundStationRepository groundStationRepository,
            ContactWindowRepository contactWindowRepository, ApplicationEventPublisher eventPublisher) {
        this.groundStationRepository = groundStationRepository;
        this.contactWindowRepository = contactWindowRepository;
        this.eventPublisher = eventPublisher;
    }

    public List<GroundStation> getAllGroundStations() {
        return groundStationRepository.findAll();
    }

    public Optional<GroundStation> getGroundStationById(Long id) {
        return groundStationRepository.findById(id);
    }

    @Transactional
    public GroundStation createGroundStation(GroundStation groundStation) {
        GroundStation createdGroundStation = groundStationRepository.save(groundStation);
        eventPublisher.publishEvent(new PassPredictionRefreshRequested());
        return createdGroundStation;
    }

    public Optional<GroundStation> updateGroundStation(
            Long id,
            GroundStation updatedGroundStation) {

        return groundStationRepository.findById(id)
                .map(groundStation -> {

                    groundStation.setName(updatedGroundStation.getName());
                    groundStation.setLatitude(updatedGroundStation.getLatitude());
                    groundStation.setLongitude(updatedGroundStation.getLongitude());
                    groundStation.setAltitude(updatedGroundStation.getAltitude());

                    return groundStationRepository.save(groundStation);
                });
    }

    @Transactional
    public boolean deleteGroundStation(Long id) {

        if (!groundStationRepository.existsById(id)) {
            return false;
        }

        contactWindowRepository.deleteByGroundStationId(id);
        groundStationRepository.deleteById(id);
        eventPublisher.publishEvent(new PassPredictionRefreshRequested());

        return true;
    }
}