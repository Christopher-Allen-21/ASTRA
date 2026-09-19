package com.astra.demo.controller;

import com.astra.demo.model.Satellite;
import com.astra.demo.service.SatelliteCommandService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/satellites/{satelliteId}/commands")
public class SatelliteCommandController {

    private final SatelliteCommandService satelliteCommandService;

    public SatelliteCommandController(
            SatelliteCommandService satelliteCommandService) {
        this.satelliteCommandService = satelliteCommandService;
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
    public ResponseEntity<Satellite> deployPayload(@PathVariable Long satelliteId) {

        return satelliteCommandService.deployPayload(satelliteId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/toggle-solar-panels")
    public ResponseEntity<Satellite> toggleSolarPanels(@PathVariable Long satelliteId) {

        return satelliteCommandService.toggleSolarPanels(satelliteId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}