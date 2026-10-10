package com.astra.service;

import com.astra.model.Satellite;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.SatelliteRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class SatelliteService {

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
    public Satellite createSatellite(Satellite satellite) {
        Satellite savedSatellite = satelliteRepository.save(satellite);

        orbitalSimulationService.initializeSatellite(savedSatellite); // uses OreKit to set initial geodetic position and velocity and then run simulation

        Satellite initializedSatellite = satelliteRepository.save(satellite);
        eventPublisher.publishEvent(new PassPredictionRefreshRequested());
        return initializedSatellite;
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