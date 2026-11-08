package com.astra.controller;

import com.astra.model.Satellite;
import com.astra.model.SimulationSession;
import com.astra.service.AuthService;
import com.astra.service.SatelliteCommandService;
import com.astra.service.PassPredictionService;
import com.astra.service.OrbitalSimulationService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/api/satellites/{satelliteId}/commands")
public class SatelliteCommandController {

    private final SatelliteCommandService satelliteCommandService;
    private final PassPredictionService passPredictionService;
    private final OrbitalSimulationService orbitalSimulationService;
    private final AuthService authService;

    public SatelliteCommandController(
            SatelliteCommandService satelliteCommandService,
            PassPredictionService passPredictionService,
            OrbitalSimulationService orbitalSimulationService,
            AuthService authService
    ) {
        this.satelliteCommandService = satelliteCommandService;
        this.passPredictionService = passPredictionService;
        this.orbitalSimulationService = orbitalSimulationService;
        this.authService = authService;
    }

    @PutMapping("/altitude")
    public ResponseEntity<Satellite> changeAltitude(
            Authentication authentication,
            @PathVariable Long satelliteId,
            @RequestParam Double altitude
    ) {
        return satelliteCommandService.changeAltitude(requireSessionId(authentication), satelliteId, altitude)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/speed")
    public ResponseEntity<Satellite> changeSpeed(
            Authentication authentication,
            @PathVariable Long satelliteId,
            @RequestParam Double velocity
    ) {
        return satelliteCommandService.changeSpeed(requireSessionId(authentication), satelliteId, velocity)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/position")
    public ResponseEntity<Satellite> changePosition(
            Authentication authentication,
            @PathVariable Long satelliteId,
            @RequestParam Double latitude,
            @RequestParam Double longitude
    ) {
        return satelliteCommandService
                .changePosition(requireSessionId(authentication), satelliteId, latitude, longitude)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/battery-level")
    public ResponseEntity<Satellite> changeBatteryLevel(
            Authentication authentication,
            @PathVariable Long satelliteId,
            @RequestParam Double batteryLevel
    ) {
        return satelliteCommandService
                .changeBatteryLevel(requireSessionId(authentication), satelliteId, batteryLevel)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/temperature")
    public ResponseEntity<Satellite> changeTemperature(
            Authentication authentication,
            @PathVariable Long satelliteId,
            @RequestParam Double temperature
    ) {
        return satelliteCommandService
                .changeTemperature(requireSessionId(authentication), satelliteId, temperature)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/deploy-payload")
    public ResponseEntity<?> deployPayload(
            Authentication authentication,
            @PathVariable Long satelliteId,
            @RequestParam Long groundStationId
    ) {
        UUID sessionId = requireSessionId(authentication);
        if (!passPredictionService.isSatelliteVisible(
                satelliteId, groundStationId, orbitalSimulationService.getSimulationInstant(satelliteId))) {
            return ResponseEntity.badRequest().body("Command Failed: Satellite is out of range.");
        }
        return satelliteCommandService.deployPayload(sessionId, satelliteId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/toggle-solar-panels")
    public ResponseEntity<?> toggleSolarPanels(
            Authentication authentication,
            @PathVariable Long satelliteId,
            @RequestParam Long groundStationId
    ) {
        UUID sessionId = requireSessionId(authentication);
        if (!passPredictionService.isSatelliteVisible(
                satelliteId, groundStationId, orbitalSimulationService.getSimulationInstant(satelliteId))) {
            return ResponseEntity.badRequest().body("Command Failed: Satellite is out of range.");
        }
        return satelliteCommandService.toggleSolarPanels(sessionId, satelliteId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/divert-power")
    public ResponseEntity<?> divertPower(
            Authentication authentication,
            @PathVariable Long satelliteId,
            @RequestParam Long groundStationId
    ) {
        UUID sessionId = requireSessionId(authentication);
        if (!passPredictionService.isSatelliteVisible(
                satelliteId, groundStationId, orbitalSimulationService.getSimulationInstant(satelliteId))) {
            return ResponseEntity.badRequest().body("Command Failed: Satellite is out of range.");
        }
        return satelliteCommandService.togglePowerSource(sessionId, satelliteId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    private UUID requireSessionId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required");
        }
        SimulationSession session = authService.getActiveSimulationSessionForUser(authentication.getName());
        if (session == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No active simulation session");
        }
        return session.getId();
    }
}
