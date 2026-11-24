package com.astra.service;

import com.astra.dto.MissionDebriefResponse;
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
    private final GuestSessionService guestSessionService;
    private final MissionDebriefService missionDebriefService;

    public SimulationSessionService(
            UserRepository userRepository,
            SimulationSessionRepository simulationSessionRepository,
            SimulationScheduler simulationScheduler,
            GuestSessionService guestSessionService,
            MissionDebriefService missionDebriefService
    ) {
        this.userRepository = userRepository;
        this.simulationSessionRepository = simulationSessionRepository;
        this.simulationScheduler = simulationScheduler;
        this.guestSessionService = guestSessionService;
        this.missionDebriefService = missionDebriefService;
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

            finishSession(user, session);
        }

        SimulationSession session = new SimulationSession(user, mode, SimulationStatus.ACTIVE);
        return simulationSessionRepository.save(session);
    }

    /**
     * Ends the user's ongoing session. A guest's session is deleted, so its debrief can no longer be
     * fetched later; it is returned here instead. Registered users get an empty result and fetch
     * their debrief from the debrief endpoint.
     */
    @Transactional
    public Optional<MissionDebriefResponse> endActiveSession(String username) {
        User user = findUser(username);
        Optional<SimulationSession> ongoing = findOngoingSession(user.getId());
        if (ongoing.isEmpty()) {
            return Optional.empty();
        }

        SimulationSession session = ongoing.get();
        Optional<MissionDebriefResponse> guestDebrief = user.isGuestAccount()
                ? missionDebriefService.debriefFor(session)
                : Optional.empty();
        finishSession(user, session);
        return guestDebrief;
    }

    // Registered users' sessions are kept as COMPLETED; guests' sessions are deleted
    private void finishSession(User user, SimulationSession session) {
        if (user.isGuestAccount()) {
            guestSessionService.discardSession(session);
            return;
        }
        simulationScheduler.stopAndHibernateSession(session.getId());
        session.setStatus(SimulationStatus.COMPLETED);
        simulationSessionRepository.save(session);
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
