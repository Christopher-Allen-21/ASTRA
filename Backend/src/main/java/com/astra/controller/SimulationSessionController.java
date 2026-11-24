package com.astra.controller;

import com.astra.dto.SimulationSessionRequest;
import com.astra.dto.SimulationSessionResponse;
import com.astra.model.SimulationMode;
import com.astra.model.SimulationSession;
import com.astra.service.SimulationScheduler;
import com.astra.service.SimulationSessionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/simulation/sessions")
public class SimulationSessionController {

    private final SimulationSessionService simulationSessionService;
    private final SimulationScheduler simulationScheduler;

    public SimulationSessionController(
            SimulationSessionService simulationSessionService,
            SimulationScheduler simulationScheduler
    ) {
        this.simulationSessionService = simulationSessionService;
        this.simulationScheduler = simulationScheduler;
    }

    @PostMapping
    public ResponseEntity<?> startSession(
            Authentication authentication,
            @RequestBody SimulationSessionRequest request
    ) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Authentication is required"));
        }
        if (request == null || request.mode() == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "mode is required"));
        }

        SimulationSession session = simulationSessionService.startOrResumeSession(
                authentication.getName(),
                request.mode()
        );

        return ResponseEntity.ok(toResponse(session));
    }


    // Responds 200 with the mission debrief when a guest ends a finished mission, as the guest's
    // session is deleted and the debrief can't be fetched afterwards; otherwise 204
    @PostMapping("/end")
    public ResponseEntity<?> endSession(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        return simulationSessionService.endActiveSession(authentication.getName())
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    private SimulationSessionResponse toResponse(SimulationSession session) {
        return new SimulationSessionResponse(
                session.getId().toString(),
                session.getMode().name(),
                session.getStatus().name(),
                simulationScheduler.getSpeedMultiplier(session.getId()),
                simulationScheduler.isPaused(session.getId())
        );
    }
}
