package com.astra.demo.service;

import com.astra.demo.model.Satellite;
import com.astra.demo.repository.SatelliteRepository;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SimulationScheduler {

    private final SatelliteRepository satelliteRepository;
    private final OrbitalSimulationService orbitalSimulationService;

    public SimulationScheduler(
            SatelliteRepository satelliteRepository,
            OrbitalSimulationService orbitalSimulationService) {

        this.satelliteRepository = satelliteRepository;

        this.orbitalSimulationService = orbitalSimulationService;
    }

    @Scheduled(fixedRate = 1000)
    public void updateSatellites() {

        List<Satellite> satellites = satelliteRepository.findAll();

        for (Satellite satellite : satellites) {

            try {
                orbitalSimulationService
                        .propagateSatellite(
                                satellite.getId(),
                                1.0);

            } 
            catch (Exception e) {
                System.err.println("Failed to propagate satellite " + satellite.getId() + ": " + e.getMessage());
            }
        }
    }
}