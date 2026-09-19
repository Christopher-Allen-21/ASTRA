package com.astra.demo.service;

import com.astra.demo.model.Satellite;
import com.astra.demo.repository.SatelliteRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class SatelliteCommandService {

    private final SatelliteRepository satelliteRepository;

    public SatelliteCommandService(SatelliteRepository satelliteRepository) {
        this.satelliteRepository = satelliteRepository;
    }

    public Optional<Satellite> changeAltitude(Long satelliteId, Double altitude) {

        return satelliteRepository.findById(satelliteId)
                .map(satellite -> {
                    satellite.setAltitude(altitude);
                    return satelliteRepository.save(satellite);
                });
    }

    public Optional<Satellite> changeSpeed(Long satelliteId, Double velocity) {

        return satelliteRepository.findById(satelliteId)
                .map(satellite -> {
                    satellite.setVelocity(velocity);
                    return satelliteRepository.save(satellite);
                });
    }

    public Optional<Satellite> changePosition(Long satelliteId, Double latitude, Double longitude) {

        return satelliteRepository.findById(satelliteId)
                .map(satellite -> {
                    satellite.setLatitude(latitude);
                    satellite.setLongitude(longitude);
                    return satelliteRepository.save(satellite);
                });
    }

    public Optional<Satellite> changeBatteryLevel(Long satelliteId, Double batteryLevel) {

        return satelliteRepository.findById(satelliteId)
                .map(satellite -> {
                    satellite.setBatteryLevel(batteryLevel);
                    return satelliteRepository.save(satellite);
                });
    }

    public Optional<Satellite> changeTemperature(
            Long satelliteId,
            Double temperature) {

    return satelliteRepository.findById(satelliteId)
            .map(satellite -> {
                satellite.setTemperature(temperature);
                return satelliteRepository.save(satellite);
            });
    }

    public Optional<Satellite> deployPayload(Long satelliteId) {

        return satelliteRepository.findById(satelliteId)
                .map(satellite -> {
                    satellite.setPayloadDeployed(true);
                    return satelliteRepository.save(satellite);
                });
    }

    public Optional<Satellite> toggleSolarPanels(Long satelliteId) {
        return satelliteRepository.findById(satelliteId)
                .map(satellite -> {
                    satellite.setSolarPanelsDeployed(!satellite.getSolarPanelsDeployed());
                    return satelliteRepository.save(satellite);
                });
    }
}