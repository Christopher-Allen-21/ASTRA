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
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthService {

    public static final String GUEST_USERNAME_PREFIX = "guest-";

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
        if (normalizedUsername.toLowerCase(Locale.ROOT).startsWith(GUEST_USERNAME_PREFIX)) {
            throw new IllegalArgumentException("Usernames starting with '" + GUEST_USERNAME_PREFIX + "' are reserved for guests");
        }
        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new IllegalArgumentException("Username '" + normalizedUsername + "' is already taken");
        }

        String hashedPassword = passwordEncoder.encode(password);
        User newUser = new User(normalizedUsername, hashedPassword);
        return userRepository.save(newUser);
    }

    /**
     * Creates a throwaway guest account. Its password is random and never returned, so the account can
     * only be used through the returned token.
     */
    @Transactional
    public User createGuestUser() {
        String username;
        do {
            username = GUEST_USERNAME_PREFIX + UUID.randomUUID().toString().substring(0, 8);
        } while (userRepository.existsByUsername(username));

        User guest = new User(username, passwordEncoder.encode(UUID.randomUUID().toString()));
        guest.setGuest(true);
        return userRepository.save(guest);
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
