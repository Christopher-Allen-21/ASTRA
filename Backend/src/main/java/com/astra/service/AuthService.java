package com.astra.service;

import com.astra.model.SimulationSession;
import com.astra.model.SimulationStatus;
import com.astra.model.User;
import com.astra.repository.SimulationSessionRepository;
import com.astra.repository.UserRepository;
import com.astra.security.JwtTokenProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final SimulationSessionRepository simulationSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    public AuthService(
            UserRepository userRepository,
            SimulationSessionRepository simulationSessionRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider
    ) {
        this.userRepository = userRepository;
        this.simulationSessionRepository = simulationSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    /**
     * Registers a new user with a BCrypt-hashed password.
     */
    @Transactional
    public User registerUser(String username, String password) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Username cannot be empty");
        }
        if (password == null || password.length() < 6) {
            throw new IllegalArgumentException("Password must be at least 6 characters");
        }

        String normalizedUsername = username.trim();
        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new IllegalArgumentException("Username '" + normalizedUsername + "' is already taken");
        }

        String hashedPassword = passwordEncoder.encode(password);
        User newUser = new User(normalizedUsername, hashedPassword);
        return userRepository.save(newUser);
    }

    /**
     * Authenticates a user and returns a signed JWT token.
     */
    @Transactional(readOnly = true)
    public String loginUser(String username, String password) {
        if (username == null || password == null) {
            throw new IllegalArgumentException("Invalid username or password");
        }

        User user = userRepository.findByUsername(username.trim())
                .orElseThrow(() -> new IllegalArgumentException("Invalid username or password"));

        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid username or password");
        }

        return generateToken(user);
    }

    /**
     * Finds the user's latest ongoing (ACTIVE or PAUSED) SimulationSession, or returns null if none exists.
     */
    @Transactional(readOnly = true)
    public SimulationSession getActiveSimulationSessionForUser(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }

        return userRepository.findByUsername(username.trim())
                .flatMap(user -> simulationSessionRepository
                        .findFirstByUser_IdAndStatusInOrderByUpdatedAtDesc(
                                user.getId(),
                                List.of(SimulationStatus.ACTIVE, SimulationStatus.PAUSED)
                        ))
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public Optional<User> findByUsername(String username) {
        if (username == null || username.isBlank()) {
            return Optional.empty();
        }
        return userRepository.findByUsername(username.trim());
    }

    public String generateToken(User user) {
        return jwtTokenProvider.generateToken(user);
    }

    public Optional<String> validateAndExtractUsername(String token) {
        return jwtTokenProvider.extractUsername(token);
    }
}
