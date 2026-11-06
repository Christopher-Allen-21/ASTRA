package com.astra.controller;

import com.astra.model.SimulationSession;
import com.astra.service.AuthService;
import com.astra.service.SimulationScheduler;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/simulation")
public class SimulationController {
    private final SimulationScheduler scheduler;
    private final AuthService authService;

    public SimulationController(SimulationScheduler scheduler, AuthService authService) {
        this.scheduler = scheduler;
        this.authService = authService;
    }

    @GetMapping("/speed")
    public SpeedState getSpeed(Authentication authentication) {
        return new SpeedState(scheduler.getSpeedMultiplier(requireSessionId(authentication)));
    }

    @GetMapping("/pause")
    public ResponseEntity<Map<String, Boolean>> getPauseState(Authentication authentication) {
        return ResponseEntity.ok(Map.of("paused", scheduler.isPaused(requireSessionId(authentication))));
    }

    @PutMapping("/speed")
    public ResponseEntity<?> setSpeed(Authentication authentication, @RequestBody SpeedState request) {
        UUID sessionId = requireSessionId(authentication);
        if (request == null || request.speedMultiplier() == null
                || !scheduler.setSpeedMultiplier(sessionId, request.speedMultiplier())) {
            return ResponseEntity.badRequest().body("speedMultiplier must be 1, 2, or 10");
        }
        return ResponseEntity.ok(request);
    }

    @PostMapping("/pause")
    public ResponseEntity<Map<String, Boolean>> togglePause(
            Authentication authentication,
            @RequestBody Map<String, Boolean> payload
    ) {
        UUID sessionId = requireSessionId(authentication);
        boolean pauseRequested = payload.getOrDefault("paused", true);
        boolean currentState = scheduler.setPaused(sessionId, pauseRequested);
        return ResponseEntity.ok(Map.of("paused", currentState));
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

    public record SpeedState(Integer speedMultiplier) {}
}
