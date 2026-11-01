package com.astra.service;

import com.astra.model.SimulationMode;
import com.astra.model.SimulationSession;
import com.astra.model.SimulationStatus;
import com.astra.model.User;
import com.astra.repository.SimulationSessionRepository;
import com.astra.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class SimulationSessionService {

    private final UserRepository userRepository;
    private final SimulationSessionRepository simulationSessionRepository;
    private final SimulationScheduler simulationScheduler;

    public SimulationSessionService(
            UserRepository userRepository,
            SimulationSessionRepository simulationSessionRepository,
            SimulationScheduler simulationScheduler
    ) {
        this.userRepository = userRepository;
        this.simulationSessionRepository = simulationSessionRepository;
        this.simulationScheduler = simulationScheduler;
    }

    /**
     * Resumes the user's ongoing session when it matches the requested mode.
     * Otherwise the previous session is completed and a new one is created.
     */
    @Transactional
    public SimulationSession startOrResumeSession(String username, SimulationMode mode) {
        User user = findUser(username);
        Optional<SimulationSession> existingSession = findOngoingSession(user.getId());

        if (existingSession.isPresent()) {
            SimulationSession session = existingSession.get();
            if (session.getMode() == mode) {
                if (session.getStatus() != SimulationStatus.ACTIVE) {
                    session.setStatus(SimulationStatus.ACTIVE);
                    simulationSessionRepository.save(session);
                }
                return session;
            }

            simulationScheduler.stopAndHibernateSession(session.getId());
            session.setStatus(SimulationStatus.COMPLETED);
            simulationSessionRepository.save(session);
        }

        SimulationSession session = new SimulationSession(user, mode, SimulationStatus.ACTIVE);
        return simulationSessionRepository.save(session);
    }

    @Transactional
    public void endActiveSession(String username) {
        User user = findUser(username);
        findOngoingSession(user.getId()).ifPresent(session -> {
            simulationScheduler.stopAndHibernateSession(session.getId());
            session.setStatus(SimulationStatus.COMPLETED);
            simulationSessionRepository.save(session);
        });
    }

    private User findUser(String username) {
        if (username == null || username.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required");
        }
        return userRepository.findByUsername(username.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
    }

    private Optional<SimulationSession> findOngoingSession(UUID userId) {
        return simulationSessionRepository.findFirstByUser_IdAndStatusInOrderByUpdatedAtDesc(
                userId,
                List.of(SimulationStatus.ACTIVE, SimulationStatus.PAUSED)
        );
    }
}
