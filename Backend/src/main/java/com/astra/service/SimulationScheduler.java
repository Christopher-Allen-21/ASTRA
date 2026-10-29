package com.astra.service;

import com.astra.model.Satellite;
import com.astra.model.GroundStation;
import com.astra.repository.SatelliteRepository;
import com.astra.service.scenario.ScenarioEngine;
import org.springframework.context.event.EventListener;
import org.springframework.boot.context.event.ApplicationReadyEvent;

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
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import com.astra.dto.OrbitalTelemetry;
import com.astra.dto.OrbitPathPoint;

@Service
public class SimulationScheduler {

    private final OrbitalSimulationService orbitalSimulationService;
    private final SatelliteRepository satelliteRepository;
    private final GroundStationService groundStationService;
    private final PassPredictionService passPredictionService;

    private Propagator buildTemporaryPropagator(Satellite satellite) {
        // Predict from where the satellite is in the simulation now, not from the elements it launched with
        KeplerianPropagator livePropagator = orbitalSimulationService.getPropagator(satellite.getId());
        AbsoluteDate simulationDate = orbitalSimulationService.getCurrentSimulationDate(satellite.getId());
        if (livePropagator != null && simulationDate != null) {
            // Shifting the immutable initial orbit avoids sharing the live propagator with the simulation tick
            Orbit initialOrbit = livePropagator.getInitialState().getOrbit();
            return new KeplerianPropagator(initialOrbit.shiftedBy(simulationDate.durationFrom(initialOrbit.getDate())));
        }

        Frame inertialFrame = FramesFactory.getEME2000();
        AbsoluteDate initialDate = new AbsoluteDate(Instant.now().toString(), TimeScalesFactory.getUTC());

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

    private final TelemetryWebSocketHandler telemetry;
    private final ScenarioEngine scenarioEngine;

    private final AtomicBoolean isPaused = new AtomicBoolean(false);
    private volatile int speedMultiplier = 1;

    public int getSpeedMultiplier() {
        return speedMultiplier;
    }

    public boolean setSpeedMultiplier(int multiplier) {
        if (multiplier != 1 && multiplier != 2 && multiplier != 10) {
            return false;
        }
        speedMultiplier = multiplier;
        return true;
    }

    public boolean setPaused(boolean paused) {
        this.isPaused.set(paused);
        return this.isPaused.get();
    }

    public boolean isPaused() {
        return this.isPaused.get();
    }

    public SimulationScheduler(
            SatelliteRepository satelliteRepository,
            OrbitalSimulationService orbitalSimulationService,
            GroundStationService groundStationService,
            PassPredictionService passPredictionService,
            TelemetryWebSocketHandler telemetry,
            ScenarioEngine scenarioEngine
    ) {
        this.satelliteRepository = satelliteRepository;
        this.orbitalSimulationService = orbitalSimulationService;
        this.groundStationService = groundStationService;
        this.passPredictionService = passPredictionService;
        this.telemetry = telemetry;
        this.scenarioEngine = scenarioEngine;
    }


    @Scheduled(cron = "0 0 0 * * *") // Runs daily at midnight
    @EventListener(ApplicationReadyEvent.class) // Runs at application startup
    public synchronized void generateDailyPassPredictions() {
        System.out.println("Starting daily orbit pass predictions");

        List<Satellite> satellites = satelliteRepository.findAll();
        List<GroundStation> stations = groundStationService.getAllGroundStations();

        passPredictionService.deleteAllWindows();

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

        System.out.println("Daily orbit pass predictions completed");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void refreshPredictionsAfterDataChange(PassPredictionRefreshRequested event) {
        generateDailyPassPredictions();
    }

    @Scheduled(fixedRate = 1000) // Runs once a second
    public void updateSatellites() {

        if (isPaused.get()) {
            return;
        }
        
        List<Satellite> satellites = satelliteRepository.findAll();
        List<OrbitalTelemetry> updates = new ArrayList<>();
        int tickSpeed = speedMultiplier; // Every satellite in this tick uses the same speed.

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
            } 
            catch (Exception e) {
                if (satelliteRepository.existsById(satellite.getId())) {
                    System.err.println("Failed to propagate satellite " + satellite.getId() + " (" + satellite.getName() + "): " + e.getMessage());
                }
            }
        }
        telemetry.publish(updates, tickSpeed);
    }
}