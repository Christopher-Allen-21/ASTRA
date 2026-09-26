package com.astra.demo.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.astra.demo.model.Satellite;
import com.astra.demo.service.SatelliteService;
import com.astra.demo.service.CommunicationSimulationService;

import com.astra.demo.dto.CommunicationSimulationModels.CommunicationSimulationRequest;
import com.astra.demo.dto.CommunicationSimulationModels.TelemetryPoint;

@RestController
@RequestMapping("/api/satellites")
public class SatelliteController {

    private final SatelliteService satelliteService;
    private final CommunicationSimulationService communicationSimulationService;

    public SatelliteController(SatelliteService satelliteService, CommunicationSimulationService communicationSimulationService) {
        this.satelliteService = satelliteService;
        this.communicationSimulationService = communicationSimulationService;
    }

    @GetMapping
    public List<Satellite> getAllSatellites() {
        return satelliteService.getAllSatellites();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Satellite> getSatelliteById(@PathVariable Long id) {

        return satelliteService.getSatelliteById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<Satellite> createSatellite(
            @RequestBody Satellite satellite) {

        Satellite createdSatellite =
                satelliteService.createSatellite(satellite);

        return ResponseEntity.ok(createdSatellite);
    }

    @PostMapping("/simulate")
    public ResponseEntity<List<TelemetryPoint>> simulateCommunicationPass(@RequestBody CommunicationSimulationRequest request) {
        List<TelemetryPoint> results = communicationSimulationService.simulatePass(request);
        return ResponseEntity.ok(results);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Satellite> updateSatellite(
            @PathVariable Long id,
            @RequestBody Satellite satellite) {

        return satelliteService.updateSatellite(id, satellite)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteSatellite(@PathVariable Long id) {

        if (!satelliteService.deleteSatellite(id)) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.noContent().build();
    }
}