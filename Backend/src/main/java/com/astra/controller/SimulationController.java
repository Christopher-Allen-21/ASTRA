package com.astra.controller;

import com.astra.service.SimulationScheduler;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/simulation")
public class SimulationController {
    private final SimulationScheduler scheduler;

    public SimulationController(SimulationScheduler scheduler) {
        this.scheduler = scheduler;
    }

    @GetMapping("/speed")
    public SpeedState getSpeed() {
        return new SpeedState(scheduler.getSpeedMultiplier());
    }

    @GetMapping("/pause")
    public ResponseEntity<Map<String, Boolean>> getPauseState() {
        return ResponseEntity.ok(Map.of("paused", scheduler.isPaused()));
    }

    @PutMapping("/speed")
    public ResponseEntity<?> setSpeed(@RequestBody SpeedState request) {
        if (request == null || request.speedMultiplier() == null || !scheduler.setSpeedMultiplier(request.speedMultiplier())) {
            return ResponseEntity.badRequest().body("speedMultiplier must be 1, 2, or 10");
        }
        return ResponseEntity.ok(request);
    }

    @PostMapping("/pause")
    public ResponseEntity<Map<String, Boolean>> togglePause(@RequestBody Map<String, Boolean> payload) {
        boolean pauseRequested = payload.getOrDefault("paused", true);
        boolean currentState = scheduler.setPaused(pauseRequested);
        return ResponseEntity.ok(Map.of("paused", currentState));
    }

    public record SpeedState(Integer speedMultiplier) {}
}
