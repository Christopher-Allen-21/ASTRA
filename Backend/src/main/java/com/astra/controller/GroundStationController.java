package com.astra.controller;

import com.astra.model.GroundStation;
import com.astra.model.SimulationSession;
import com.astra.service.AuthService;
import com.astra.service.GroundStationService;

import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ground-stations")
public class GroundStationController {

    private final GroundStationService groundStationService;
    private final AuthService authService;

    public GroundStationController(GroundStationService groundStationService, AuthService authService) {
        this.groundStationService = groundStationService;
        this.authService = authService;
    }

    @GetMapping
    public List<GroundStation> getAllGroundStations(Authentication authentication) {
        SimulationSession session = authService.getActiveSimulationSessionForUser(authentication.getName());
        if (session == null) {
            return List.of();
        }
        return groundStationService.getGroundStationsForSimulationSession(session);
    }

    @GetMapping("/{id}")
    public ResponseEntity<GroundStation> getGroundStationById(
            @PathVariable Long id) {

        return groundStationService.getGroundStationById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<GroundStation> createGroundStation(
            @RequestBody GroundStation groundStation,
            Authentication authentication) {

        SimulationSession session = authService.getActiveSimulationSessionForUser(
                authentication == null ? null : authentication.getName());
        if (session == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Start a simulation session before creating ground stations");
        }

        GroundStation createdGroundStation = groundStationService.createGroundStation(groundStation, session);

        return ResponseEntity.ok(createdGroundStation);
    }

    @PutMapping("/{id}")
    public ResponseEntity<GroundStation> updateGroundStation(
            @PathVariable Long id,
            @RequestBody GroundStation groundStation) {

        return groundStationService.updateGroundStation(id, groundStation)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteGroundStation(@PathVariable Long id) {

        if (!groundStationService.deleteGroundStation(id)) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleRequestError(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode())
                .body(Map.of("message", exception.getReason() == null ? "Request failed" : exception.getReason()));
    }
}