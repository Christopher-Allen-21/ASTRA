package com.astra.service;

import com.astra.model.Satellite;
import com.astra.model.SimulationSession;
import com.astra.model.User;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.GroundStationRepository;
import com.astra.repository.MissionRunRepository;
import com.astra.repository.SatelliteRepository;
import com.astra.repository.SimulationSessionRepository;
import com.astra.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Guests play like registered users, but nothing they do is kept: a guest's session and everything in it
 * (satellites, ground stations, contact windows, mission runs) is deleted when the session ends, and the
 * guest account itself is deleted on logout or once its token has expired.
 */
@Service
public class GuestSessionService {

    private static final Logger log = LoggerFactory.getLogger(GuestSessionService.class);

    private final UserRepository userRepository;
    private final SimulationSessionRepository simulationSessionRepository;
    private final SatelliteRepository satelliteRepository;
    private final GroundStationRepository groundStationRepository;
    private final ContactWindowRepository contactWindowRepository;
    private final MissionRunRepository missionRunRepository;
    private final SimulationScheduler simulationScheduler;
    private final OrbitalSimulationService orbitalSimulationService;
    private final long guestLifetimeSeconds;

    public GuestSessionService(
            UserRepository userRepository,
            SimulationSessionRepository simulationSessionRepository,
            SatelliteRepository satelliteRepository,
            GroundStationRepository groundStationRepository,
            ContactWindowRepository contactWindowRepository,
            MissionRunRepository missionRunRepository,
            SimulationScheduler simulationScheduler,
            OrbitalSimulationService orbitalSimulationService,
            @Value("${astra.jwt.expiration-seconds:86400}") long guestLifetimeSeconds
    ) {
        this.userRepository = userRepository;
        this.simulationSessionRepository = simulationSessionRepository;
        this.satelliteRepository = satelliteRepository;
        this.groundStationRepository = groundStationRepository;
        this.contactWindowRepository = contactWindowRepository;
        this.missionRunRepository = missionRunRepository;
        this.simulationScheduler = simulationScheduler;
        this.orbitalSimulationService = orbitalSimulationService;
        this.guestLifetimeSeconds = guestLifetimeSeconds;
    }

    /**
     * Stops a guest session and deletes it with everything created in it. The guest's mission runs are
     * deleted too; a guest only ever has one session, so they all belong to this one.
     */
    @Transactional
    public void discardSession(SimulationSession session) {
        UUID sessionId = session.getId();
        simulationScheduler.stopAndHibernateSession(sessionId);

        contactWindowRepository.deleteBySimulationSessionId(sessionId);

        // The session points at its mission run, so unlink it before the run is deleted
        session.setMissionRun(null);
        simulationSessionRepository.save(session);
        if (session.getUser() != null) {
            missionRunRepository.deleteAll(missionRunRepository.findByUser_Id(session.getUser().getId()));
        }

        // Satellites before ground stations, since a satellite references its launch site
        List<Satellite> satellites = satelliteRepository.findBySimulationSession_Id(sessionId);
        satelliteRepository.deleteAll(satellites);
        groundStationRepository.deleteAll(groundStationRepository.findBySimulationSession_Id(sessionId));
        simulationSessionRepository.delete(session);

        satellites.forEach(satellite -> orbitalSimulationService.removeSatellite(satellite.getId()));
    }

    /**
     * Deletes a guest account and all of its data. Does nothing for registered users.
     */
    @Transactional
    public void deleteGuest(User user) {
        if (user == null || !user.isGuestAccount()) {
            return;
        }
        simulationSessionRepository.findByUser_Id(user.getId()).forEach(this::discardSession);
        missionRunRepository.deleteAll(missionRunRepository.findByUser_Id(user.getId()));
        userRepository.delete(user);
    }

    /**
     * Removes guests who left without logging out. A guest's token stops working when it expires,
     * so after that nobody can use the account again.
     */
    @Scheduled(fixedDelayString = "${astra.guest.cleanup-interval-ms:3600000}",
            initialDelayString = "${astra.guest.cleanup-initial-delay-ms:60000}")
    @Transactional
    public void purgeExpiredGuests() {
        Date cutoff = Date.from(Instant.now().minusSeconds(guestLifetimeSeconds));
        List<User> expired = userRepository.findByGuestTrueAndCreatedAtBefore(cutoff);
        for (User guest : expired) {
            try {
                deleteGuest(guest);
            } catch (Exception exception) {
                log.warn("Could not delete expired guest {}: {}", guest.getUsername(), exception.getMessage());
            }
        }
        if (!expired.isEmpty()) {
            log.info("Deleted {} expired guest account(s)", expired.size());
        }
    }
}
