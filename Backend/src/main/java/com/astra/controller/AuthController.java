package com.astra.controller;

import com.astra.dto.AuthRequest;
import com.astra.dto.AuthResponse;
import com.astra.model.SimulationSession;
import com.astra.model.User;
import com.astra.service.AuthService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, String>> registerUser(@RequestBody AuthRequest request) {
        try {
            authService.registerUser(request.getUsername(), request.getPassword());
            return ResponseEntity.ok(Map.of("message", "User registered successfully"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> loginUser(@RequestBody AuthRequest request) {
        try {
            String token = authService.loginUser(request.getUsername(), request.getPassword());
            SimulationSession activeSession = authService.getActiveSimulationSessionForUser(request.getUsername());

            AuthResponse.AuthResponseBuilder response = AuthResponse.builder()
                    .token(token)
                    .username(request.getUsername());

            if (activeSession != null) {
                response.activeSessionId(activeSession.getId().toString())
                        .mode(activeSession.getMode().toString());
            }

            return ResponseEntity.ok(response.build());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, String>> currentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        return authService.findByUsername(authentication.getName())
                .map(this::toUserResponse)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
    }

    private Map<String, String> toUserResponse(User user) {
        return Map.of(
                "username", user.getUsername(),
                "userId", user.getId().toString()
        );
    }
}
