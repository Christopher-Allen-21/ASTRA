package com.astra.controller;

import com.astra.dto.AuthRequest;
import com.astra.dto.AuthResponse;
import com.astra.model.SimulationSession;
import com.astra.model.User;
import com.astra.service.AuthService;
import com.astra.service.GuestSessionService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final GuestSessionService guestSessionService;

    public AuthController(AuthService authService, GuestSessionService guestSessionService) {
        this.authService = authService;
        this.guestSessionService = guestSessionService;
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

    // Plays without an account; nothing the guest does is saved
    @PostMapping("/guest")
    public ResponseEntity<AuthResponse> loginAsGuest() {
        User guest = authService.createGuestUser();
        return ResponseEntity.ok(AuthResponse.builder()
                .token(authService.generateToken(guest))
                .username(guest.getUsername())
                .guest(true)
                .build());
    }

    // Called when a guest leaves; deletes the guest account and everything it created
    @DeleteMapping("/guest")
    public ResponseEntity<Map<String, String>> endGuest(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        User user = authService.findByUsername(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!user.isGuestAccount()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Only guest accounts can be deleted this way"));
        }
        
        guestSessionService.deleteGuest(user);
        return ResponseEntity.noContent().build();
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
                "userId", user.getId().toString(),
                "guest", String.valueOf(user.isGuestAccount())
        );
    }
}
