package com.astra.controller;

import com.astra.model.Satellite;
import com.astra.service.SatelliteCommandService;
import com.astra.service.PassPredictionService;
import com.astra.service.OrbitalSimulationService;

import org.orekit.time.AbsoluteDate;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/satellites/{satelliteId}/commands")
public class SatelliteCommandController {

    private final SatelliteCommandService satelliteCommandService;
    private final PassPredictionService passPredictionService;
    private final OrbitalSimulationService orbitalSimulationService;

    public SatelliteCommandController(SatelliteCommandService satelliteCommandService, PassPredictionService passPredictionService, OrbitalSimulationService orbitalSimulationService) {
        this.satelliteCommandService = satelliteCommandService;
        this.passPredictionService = passPredictionService;
        this.orbitalSimulationService = orbitalSimulationService;
    }

    @PutMapping("/altitude")
    public ResponseEntity<Satellite> changeAltitude(@PathVariable Long satelliteId, @RequestParam Double altitude) {

        return satelliteCommandService.changeAltitude(satelliteId, altitude)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/speed")
    public ResponseEntity<Satellite> changeSpeed(@PathVariable Long satelliteId, @RequestParam Double velocity) {

        return satelliteCommandService.changeSpeed(satelliteId, velocity)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/position")
    public ResponseEntity<Satellite> changePosition(@PathVariable Long satelliteId, @RequestParam Double latitude, @RequestParam Double longitude) {

        return satelliteCommandService
                .changePosition(satelliteId, latitude, longitude)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/battery-level")
    public ResponseEntity<Satellite> changeBatteryLevel(@PathVariable Long satelliteId, @RequestParam Double batteryLevel) {

        return satelliteCommandService
                .changeBatteryLevel(satelliteId, batteryLevel)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/temperature")
    public ResponseEntity<Satellite> changeTemperature(@PathVariable Long satelliteId, @RequestParam Double temperature) {

        return satelliteCommandService
                .changeTemperature(satelliteId, temperature)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/deploy-payload")
    public ResponseEntity<?> deployPayload(@PathVariable Long satelliteId, @RequestParam Long groundStationId) {

        if (!passPredictionService.isSatelliteVisible(satelliteId, groundStationId, orbitalSimulationService.getSimulationInstant(satelliteId))) {
            return ResponseEntity.badRequest().body("Command Failed: Satellite is out of range.");
        } else {
            return satelliteCommandService.deployPayload(satelliteId)
                    .map(ResponseEntity::ok)
                    .orElse(ResponseEntity.notFound().build());
        }

    }

    @PutMapping("/toggle-solar-panels")
    public ResponseEntity<?> toggleSolarPanels(@PathVariable Long satelliteId, @RequestParam Long groundStationId) {

        if (!passPredictionService.isSatelliteVisible(satelliteId, groundStationId, orbitalSimulationService.getSimulationInstant(satelliteId))) {
            return ResponseEntity.badRequest().body("Command Failed: Satellite is out of range.");
        } else {
            return satelliteCommandService.toggleSolarPanels(satelliteId)
                    .map(ResponseEntity::ok)
                    .orElse(ResponseEntity.notFound().build());
        }

    }
}