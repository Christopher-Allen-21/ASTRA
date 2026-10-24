package com.astra.controller;

import com.astra.model.GroundStation;
import com.astra.service.GroundStationService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ground-stations")
public class GroundStationController {

    private final GroundStationService groundStationService;

    public GroundStationController(GroundStationService groundStationService) {
        this.groundStationService = groundStationService;
    }

    @GetMapping
    public List<GroundStation> getAllGroundStations() {
        return groundStationService.getAllGroundStations();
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
            @RequestBody GroundStation groundStation) {

        GroundStation createdGroundStation = groundStationService.createGroundStation(groundStation);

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