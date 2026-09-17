package com.astra.demo.service;

import com.astra.demo.model.Satellite;
import com.astra.demo.repository.SatelliteRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class SatelliteService {

    private final SatelliteRepository satelliteRepository;

    public SatelliteService(SatelliteRepository satelliteRepository) {
        this.satelliteRepository = satelliteRepository;
    }

    public List<Satellite> getAllSatellites() {
        return satelliteRepository.findAll();
    }

    public Optional<Satellite> getSatelliteById(Long id) {
        return satelliteRepository.findById(id);
    }

    public Satellite createSatellite(Satellite satellite) {
        return satelliteRepository.save(satellite);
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

    public boolean deleteSatellite(Long id) {

        if (!satelliteRepository.existsById(id)) {
            return false;
        }

        satelliteRepository.deleteById(id);

        return true;
    }
}