package com.astra.service;

import com.astra.dto.LeaderboardRowResponse;
import com.astra.dto.MissionDebriefResponse;
import com.astra.model.GroundStation;
import com.astra.model.MissionRun;
import com.astra.model.MissionStatus;
import com.astra.model.Satellite;
import com.astra.model.Scenario;
import com.astra.model.SimulationMode;
import com.astra.model.SimulationSession;
import com.astra.model.SimulationStatus;
import com.astra.model.User;
import com.astra.repository.GroundStationRepository;
import com.astra.repository.MissionRunRepository;
import com.astra.repository.SatelliteRepository;
import com.astra.repository.ScenarioRepository;
import com.astra.repository.SimulationSessionRepository;
import com.astra.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:astra-guest;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "astra.telemetry.allowed-origins=http://localhost:5173",
        "astra.guest.cleanup-initial-delay-ms=3600000"
})
class GuestSessionServiceTest {

    @Autowired private AuthService authService;
    @Autowired private SimulationSessionService simulationSessionService;
    @Autowired private GuestSessionService guestSessionService;
    @Autowired private LeaderboardService leaderboardService;
    @Autowired private UserRepository userRepository;
    @Autowired private SimulationSessionRepository simulationSessionRepository;
    @Autowired private SatelliteRepository satelliteRepository;
    @Autowired private GroundStationRepository groundStationRepository;
    @Autowired private MissionRunRepository missionRunRepository;
    @Autowired private ScenarioRepository scenarioRepository;

    @Test
    void endingAGuestSessionDeletesItsDataAndReturnsTheDebrief() {
        User guest = authService.createGuestUser();
        assertThat(guest.isGuestAccount()).isTrue();
        assertThat(guest.getUsername()).startsWith(AuthService.GUEST_USERNAME_PREFIX);

        SimulationSession session = simulationSessionService.startOrResumeSession(guest.getUsername(), SimulationMode.SCENARIO);
        Satellite satellite = flyFinishedMission(guest, session, 650.0);

        assertThat(leaderboardUsernames()).doesNotContain(guest.getUsername());

        Optional<MissionDebriefResponse> debrief = simulationSessionService.endActiveSession(guest.getUsername());

        assertThat(debrief).isPresent();
        assertThat(debrief.get().status()).isEqualTo("COMPLETED");
        assertThat(debrief.get().score()).isEqualTo(650.0);
        assertThat(simulationSessionRepository.findById(session.getId())).isEmpty();
        assertThat(satelliteRepository.findById(satellite.getId())).isEmpty();
        assertThat(groundStationRepository.findBySimulationSession_Id(session.getId())).isEmpty();
        assertThat(missionRunRepository.findByUser_Id(guest.getId())).isEmpty();
        assertThat(userRepository.findById(guest.getId())).isPresent();
    }

    @Test
    void switchingModeAsAGuestDiscardsThePreviousSession() {
        User guest = authService.createGuestUser();
        SimulationSession freePlay = simulationSessionService.startOrResumeSession(guest.getUsername(), SimulationMode.FREE_PLAY);

        SimulationSession scenario = simulationSessionService.startOrResumeSession(guest.getUsername(), SimulationMode.SCENARIO);

        assertThat(scenario.getId()).isNotEqualTo(freePlay.getId());
        assertThat(simulationSessionRepository.findById(freePlay.getId())).isEmpty();
    }

    @Test
    void registeredUsersKeepTheirSessionsAndLeaderboardEntries() {
        User pilot = authService.registerUser("pilot-" + System.nanoTime(), "secret123");
        SimulationSession session = simulationSessionService.startOrResumeSession(pilot.getUsername(), SimulationMode.SCENARIO);
        flyFinishedMission(pilot, session, 600.0);

        Optional<MissionDebriefResponse> debrief = simulationSessionService.endActiveSession(pilot.getUsername());

        assertThat(debrief).isEmpty();
        assertThat(simulationSessionRepository.findById(session.getId()))
                .get().extracting(SimulationSession::getStatus).isEqualTo(SimulationStatus.COMPLETED);
        assertThat(leaderboardUsernames()).contains(pilot.getUsername());
    }

    @Test
    void deletingAGuestRemovesTheAccountAndAnOngoingSession() {
        User guest = authService.createGuestUser();
        SimulationSession session = simulationSessionService.startOrResumeSession(guest.getUsername(), SimulationMode.SCENARIO);
        flyFinishedMission(guest, session, 500.0);

        guestSessionService.deleteGuest(userRepository.findById(guest.getId()).orElseThrow());

        assertThat(userRepository.findById(guest.getId())).isEmpty();
        assertThat(simulationSessionRepository.findById(session.getId())).isEmpty();
    }

    @Test
    void guestUsernamesCannotBeRegistered() {
        assertThatThrownBy(() -> authService.registerUser("Guest-1234", "secret123"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // A launch from a session-owned ground station with a finished, scored mission run
    private Satellite flyFinishedMission(User user, SimulationSession session, double score) {
        GroundStation station = new GroundStation();
        station.setName("Test Pad " + System.nanoTime());
        station.setLatitude(28.5);
        station.setLongitude(-80.6);
        station.setAltitude(0.0);
        station.setSimulationSession(session);
        station = groundStationRepository.save(station);

        Satellite satellite = new Satellite();
        satellite.setName("Test Sat");
        satellite.setSimulationSession(session);
        satellite.setLaunchSite(station);
        satellite = satelliteRepository.save(satellite);

        Scenario scenario = scenarioRepository.findAll().get(0);
        MissionRun run = new MissionRun(satellite.getId(), user, scenario);
        run.setStatus(MissionStatus.COMPLETED);
        run.setElapsedSeconds(120.0);
        run.setScore(score);
        run.setIsCompleted(true);
        run = missionRunRepository.save(run);

        SimulationSession stored = simulationSessionRepository.findById(session.getId()).orElseThrow();
        stored.setMissionRun(run);
        simulationSessionRepository.save(stored);
        return satellite;
    }

    private List<String> leaderboardUsernames() {
        return leaderboardService.getLeaderboard(0, 100).stream().map(LeaderboardRowResponse::username).toList();
    }
}
