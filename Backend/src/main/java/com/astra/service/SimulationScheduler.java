package com.astra.service;

import com.astra.model.Satellite;
import com.astra.model.GroundStation;
import com.astra.repository.SatelliteRepository;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.ArrayList;
import com.astra.dto.OrbitalTelemetry;

@Service
public class SimulationScheduler {

    private final SatelliteRepository satelliteRepository;
    private final OrbitalSimulationService orbitalSimulationService;
    private final GroundStationService groundStationService;
    private final GroundStationContactService contactService;
    private final TelemetryWebSocketHandler telemetry;

    public SimulationScheduler(
            SatelliteRepository satelliteRepository,
            OrbitalSimulationService orbitalSimulationService,
            GroundStationService groundStationService,
            GroundStationContactService contactService,
            TelemetryWebSocketHandler telemetry
    ) {
        this.satelliteRepository = satelliteRepository;
        this.orbitalSimulationService = orbitalSimulationService;
        this.groundStationService = groundStationService;
        this.contactService = contactService;
        this.telemetry = telemetry;
    }

    @Scheduled(fixedRate = 1000)
    public void updateSatellites() {

        List<Satellite> satellites = satelliteRepository.findAll();
        List<GroundStation> stations = groundStationService.getAllGroundStations();
        List<OrbitalTelemetry> updates = new ArrayList<>();

        for (Satellite satellite : satellites) {

            try {
                Satellite updatedSat = orbitalSimulationService.propagateSatellite(satellite.getId(), 1.0);
                updates.add(OrbitalTelemetry.from(updatedSat));

                for (GroundStation station : stations) {
                    contactService.evaluateContact(station, updatedSat, 5.0);
                }
            } 
            catch (Exception e) {
                System.err.println("Failed to propagate satellite " + satellite.getId() + ": " + e.getMessage());
            }
        }
        telemetry.publish(updates);
    }
}
