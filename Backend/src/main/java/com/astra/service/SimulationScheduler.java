package com.astra.service;

import com.astra.dto.OrbitPathPoint;
import com.astra.dto.OrbitalTelemetry;
import com.astra.model.GroundStation;
import com.astra.model.Satellite;
import com.astra.model.SimulationSession;
import com.astra.model.SimulationStatus;
import com.astra.repository.SatelliteRepository;
import com.astra.repository.SimulationSessionRepository;
import com.astra.service.scenario.ScenarioEngine;

import jakarta.annotation.PreDestroy;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.propagation.Propagator;
import org.orekit.propagation.analytical.KeplerianPropagator;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.TimeScalesFactory;
import org.orekit.utils.Constants;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

@Service
public class SimulationScheduler {

    private final OrbitalSimulationService orbitalSimulationService;
    private final SatelliteRepository satelliteRepository;
    private final SimulationSessionRepository simulationSessionRepository;
    private final GroundStationService groundStationService;
    private final PassPredictionService passPredictionService;
    private final TelemetryWebSocketHandler telemetry;
    private final ScenarioEngine scenarioEngine;

    // Thread pool that executes ticks ONLY for currently active/online sessions
    private final ScheduledExecutorService executor = Executors.newScheduledThreadPool(
            Math.max(2, Runtime.getRuntime().availableProcessors())
    );

    // Per-session runtime state maps (keyed by SimulationSession UUID)
    private final Map<UUID, ScheduledFuture<?>> activeSessionTasks = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> sessionSpeedMultipliers = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> sessionPausedFlags = new ConcurrentHashMap<>();

    public SimulationScheduler(
            SatelliteRepository satelliteRepository,
            SimulationSessionRepository simulationSessionRepository,
            OrbitalSimulationService orbitalSimulationService,
            GroundStationService groundStationService,
            PassPredictionService passPredictionService,
            TelemetryWebSocketHandler telemetry,
            ScenarioEngine scenarioEngine
    ) {
        this.satelliteRepository = satelliteRepository;
        this.simulationSessionRepository = simulationSessionRepository;
        this.orbitalSimulationService = orbitalSimulationService;
        this.groundStationService = groundStationService;
        this.passPredictionService = passPredictionService;
        this.telemetry = telemetry;
        this.scenarioEngine = scenarioEngine;
    }

    // =========================================================================
    // Session Lifecycle Management (Start, Resume, Pause, Evict)
    // =========================================================================

    /**
     * Starts or resumes a user's simulation session.
     * Called when a user selects Free Play / Scenario, or when their WebSocket connects.
     */
    public synchronized void startOrResumeSession(UUID sessionId) {
        sessionPausedFlags.put(sessionId, false);
        sessionSpeedMultipliers.putIfAbsent(sessionId, 1);

        // Update database status to ACTIVE
        simulationSessionRepository.findById(sessionId).ifPresent(session -> {
            if (session.getStatus() != SimulationStatus.ACTIVE) {
                session.setStatus(SimulationStatus.ACTIVE);
                simulationSessionRepository.save(session);
            }
        });

        // If a task is not already running for this session, schedule it at 1000ms intervals
        activeSessionTasks.computeIfAbsent(sessionId, id -> {
            generatePassPredictionsForSession(id);
            return executor.scheduleAtFixedRate(
                    () -> updateSatellitesForSession(id),
                    0,
                    1000,
                    TimeUnit.MILLISECONDS
            );
        });
    }

    /**
     * Completely stops the CPU loop for this session (e.g., when the user disconnects or goes idle)
     * and checkpoints the session status in PostgreSQL.
     */
    public synchronized void stopAndHibernateSession(UUID sessionId) {
        sessionPausedFlags.put(sessionId, true);

        ScheduledFuture<?> task = activeSessionTasks.remove(sessionId);
        if (task != null) {
            task.cancel(false); // Let current tick finish cleanly, then stop scheduling
        }

        // Persist PAUSED status and optionally evict in-memory propagators to free RAM
        simulationSessionRepository.findById(sessionId).ifPresent(session -> {
            if (session.getStatus() == SimulationStatus.ACTIVE) {
                session.setStatus(SimulationStatus.PAUSED);
                simulationSessionRepository.save(session);
            }
        });

        // Optional: Have OrbitalSimulationService flush/remove cached propagators for this session's satellites
        List<Satellite> sessionSatellites = satelliteRepository.findBySimulationSession_Id(sessionId);
        for (Satellite sat : sessionSatellites) {
            orbitalSimulationService.evictPropagator(sat.getId());
        }
    }

    // =========================================================================
    // Per-Session Controls (UI Pause Button & Speed Multiplier)
    // =========================================================================

    public int getSpeedMultiplier(UUID sessionId) {
        return sessionSpeedMultipliers.getOrDefault(sessionId, 1);
    }

    public boolean setSpeedMultiplier(UUID sessionId, int multiplier) {
        if (multiplier != 1 && multiplier != 2 && multiplier != 10) {
            return false;
        }
        sessionSpeedMultipliers.put(sessionId, multiplier);
        return true;
    }

    /**
     * Toggles the manual pause button inside the UI while the user is still online.
     */
    public boolean setPaused(UUID sessionId, boolean paused) {
        sessionPausedFlags.put(sessionId, paused);
        return paused;
    }

    public boolean isPaused(UUID sessionId) {
        return sessionPausedFlags.getOrDefault(sessionId, false);
    }

    public boolean isSessionRunning(UUID sessionId) {
        return activeSessionTasks.containsKey(sessionId);
    }

    // =========================================================================
    // Per-Session Simulation Tick (Runs once a second per active session)
    // =========================================================================

    private void updateSatellitesForSession(UUID sessionId) {
        if ( Boolean.TRUE.equals(sessionPausedFlags.get(sessionId)) ) {
            return;
        }

        List<Satellite> satellites = satelliteRepository.findBySimulationSession_Id(sessionId);
        if (satellites.isEmpty()) {
            return;
        }

        List<OrbitalTelemetry> updates = new ArrayList<>();
        int tickSpeed = getSpeedMultiplier(sessionId); // Every satellite in this session's tick uses the same speed

        for (Satellite satellite : satellites) {
            try {
                Satellite updatedSat = orbitalSimulationService.propagateSatellite(satellite.getId(), tickSpeed);
                try {
                    scenarioEngine.onTick(updatedSat, tickSpeed);
                } catch (Exception e) {
                    System.err.println("Failed to evaluate scenario for satellite " + updatedSat.getId() + ": " + e.getMessage());
                }

                List<OrbitPathPoint> orbitPath;
                try {
                    orbitPath = orbitalSimulationService.getOrbitPath(updatedSat.getId());
                } catch (Exception e) {
                    System.err.println("Failed to calculate orbit path for satellite " + updatedSat.getId() + ": " + e.getMessage());
                    orbitPath = List.of();
                }
                updates.add(OrbitalTelemetry.from(updatedSat, orbitPath));
            } catch (Exception e) {
                if (satelliteRepository.existsById(satellite.getId())) {
                    System.err.println("Failed to propagate satellite " + satellite.getId() + " (" + satellite.getName() + "): " + e.getMessage());
                }
            }
        }

        // Publish telemetry ONLY to WebSocket clients subscribed to this sessionId
        telemetry.publishToSession(sessionId, updates, tickSpeed);
    }

    // =========================================================================
    // Pass Predictions (Scoped to Session)
    // =========================================================================

    /**
     * Generates 24-hour pass predictions strictly for a single SimulationSession.
     */
    public synchronized void generatePassPredictionsForSession(UUID sessionId) {
        System.out.println("Starting orbit pass predictions for session " + sessionId);

        List<Satellite> satellites = satelliteRepository.findBySimulationSession_Id(sessionId);
        passPredictionService.deleteWindowsForSession(sessionId);

        if (satellites.isEmpty()) {
            return;
        }

        SimulationSession session = satellites.get(0).getSimulationSession();
        List<GroundStation> stations = groundStationService.getGroundStationsForSimulationSession(session);

        for (Satellite satellite : satellites) {
            try {
                for (GroundStation station : stations) {
                    Propagator propagator = buildTemporaryPropagator(satellite);
                    passPredictionService.calculateAndSavePasses(propagator, satellite, station, 24);
                }
            } catch (Exception e) {
                System.err.println("Failed to predict passes for satellite " + satellite.getId() + " (" + satellite.getName() + "): " + e.getMessage());
            }
        }

        System.out.println("Orbit pass predictions completed for session " + sessionId);
    }

    /**
     * Daily midnight job now only refreshes predictions for sessions that are currently active in memory.
     */
    @Scheduled(cron = "0 0 0 * * *")
    public void generateDailyPassPredictionsForActiveSessions() {
        for (UUID sessionId : activeSessionTasks.keySet()) {
            generatePassPredictionsForSession(sessionId);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void refreshPredictionsAfterDataChange(PassPredictionRefreshRequested event) {
        if (event.getSessionId() != null) {
            generatePassPredictionsForSession(event.getSessionId());
        }
    }

    private Propagator buildTemporaryPropagator(Satellite satellite) {
        KeplerianPropagator livePropagator = orbitalSimulationService.getPropagator(satellite.getId());
        AbsoluteDate simulationDate = orbitalSimulationService.getCurrentSimulationDate(satellite.getId());
        if (livePropagator != null && simulationDate != null) {
            Orbit initialOrbit = livePropagator.getInitialState().getOrbit();
            return new KeplerianPropagator(initialOrbit.shiftedBy(simulationDate.durationFrom(initialOrbit.getDate())));
        }

        Frame inertialFrame = FramesFactory.getEME2000();
        // If satellite stores its last persisted simulation timestamp, use that instead of Instant.now()
        String epochStr = (satellite.getLastSimulationDateUtc() != null)
                ? satellite.getLastSimulationDateUtc()
                : Instant.now().toString();
        AbsoluteDate initialDate = new AbsoluteDate(epochStr, TimeScalesFactory.getUTC());

        KeplerianOrbit orbit = new KeplerianOrbit(
                satellite.getSemiMajorAxis(),
                satellite.getEccentricity(),
                Math.toRadians(satellite.getInclination()),
                Math.toRadians(satellite.getArgumentOfPerigee()),
                Math.toRadians(satellite.getRaan()),
                Math.toRadians(satellite.getMeanAnomaly()),
                PositionAngleType.MEAN,
                inertialFrame,
                initialDate,
                Constants.WGS84_EARTH_MU
        );

        return new KeplerianPropagator(orbit);
    }

    @PreDestroy
    public void shutdownExecutor() {
        executor.shutdownNow();
    }
}