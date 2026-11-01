package com.astra.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.astra.dto.CreateSatelliteRequest;
import com.astra.model.Satellite;
import com.astra.model.SimulationSession;
import com.astra.service.AuthService;
import com.astra.service.SatelliteService;

@RestController
@RequestMapping("/api/satellites")
public class SatelliteController {

    private final SatelliteService satelliteService;
    private final AuthService authService;

    public SatelliteController(SatelliteService satelliteService, AuthService authService) {
        this.satelliteService = satelliteService;
        this.authService = authService;
    }

    @GetMapping
    public List<Satellite> getAllSatellites(Authentication authentication) {
        SimulationSession session = authService.getActiveSimulationSessionForUser(authentication.getName());
        if (session == null) {
            return List.of();
        }
        return satelliteService.getSatellitesForSimulationSession(session);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Satellite> getSatelliteById(@PathVariable Long id) {

        return satelliteService.getSatelliteById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<Satellite> createSatellite(
            @RequestBody CreateSatelliteRequest request,
            Authentication authentication
    ) {
        SimulationSession session = authService.getActiveSimulationSessionForUser(
                authentication == null ? null : authentication.getName());
        if (session == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Start a simulation session before creating satellites");
        }

        Satellite createdSatellite = satelliteService.createSatellite(request, session);

        return ResponseEntity.status(HttpStatus.CREATED).body(createdSatellite);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleRequestError(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode())
                .body(Map.of("message", exception.getReason() == null ? "Request failed" : exception.getReason()));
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