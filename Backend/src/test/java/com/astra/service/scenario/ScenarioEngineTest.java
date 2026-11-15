package com.astra.service.scenario;

import com.astra.model.MissionRun;
import com.astra.model.MissionStatus;
import com.astra.model.Satellite;
import com.astra.model.Scenario;
import com.astra.model.ScenarioEvent;
import com.astra.model.ScenarioEventType;
import com.astra.model.ScenarioObjective;
import com.astra.model.ScenarioObjectiveType;
import com.astra.model.ScenarioTriggerType;
import com.astra.repository.MissionRunRepository;
import com.astra.repository.SatelliteRepository;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ScenarioEngineTest {
    private final MissionRunRepository missionRuns = mock(MissionRunRepository.class);
    private final SatelliteRepository satellites = mock(SatelliteRepository.class);
    private final ScenarioEngine engine = new ScenarioEngine(missionRuns, satellites, new ScenarioTriggers(),
            List.of(new BatteryFailureEventHandler(), new SolarFlareEventHandler()),
            List.of(new DeployPayloadObjectiveHandler(), new ToggleSolarPanelsObjectiveHandler()));

    @Test
    void eventFiresOnceWhenItsTriggerIsMet() {
        Scenario scenario = new Scenario();
        scenario.getEvents().add(event(10L, ScenarioEventType.SOLAR_FLARE, Map.of("batteryLoss", 30.0),
                ScenarioTriggerType.ELAPSED_TIME, Map.of("seconds", 240.0)));
        MissionRun run = runFor(scenario);
        Satellite satellite = satelliteAt(29.5, -95.0, 500_000.0);
        satellite.setBatteryLevel(90.0);
        satellite.setSolarPanelsDeployed(true);

        engine.onTick(satellite, 200);
        assertEquals(90.0, satellite.getBatteryLevel());

        engine.onTick(satellite, 40);
        engine.onTick(satellite, 10);

        assertAll(
                () -> assertEquals(60.0, satellite.getBatteryLevel()),
                () -> assertFalse(satellite.getSolarPanelsDeployed()),
                () -> assertEquals(250.0, run.getElapsedSeconds()),
                () -> assertEquals(java.util.Set.of(10L), run.getTriggeredEventIds()));
        verify(satellites, times(1)).save(satellite);
    }

    @Test
    void regionTriggerFiresWhenSatelliteEntersRegion() {
        Scenario scenario = new Scenario();
        scenario.getEvents().add(event(10L, ScenarioEventType.BATTERY_FAILURE, Map.of(),
                ScenarioTriggerType.WITHIN_REGION, Map.of("latitude", 40.7, "longitude", -74.0, "radiusKm", 300.0)));
        runFor(scenario);
        Satellite satellite = satelliteAt(29.5, -95.0, 500_000.0);
        satellite.setBatteryLevel(100.0);

        engine.onTick(satellite, 1);
        assertEquals(100.0, satellite.getBatteryLevel());

        satellite.setLatitude(40.69);
        satellite.setLongitude(-72.12);
        engine.onTick(satellite, 1);
        assertEquals(50.0, satellite.getBatteryLevel());
    }

    @Test
    void deployingPayloadInsideTargetCompletesMission() {
        Scenario scenario = new Scenario();
        scenario.getObjectives().add(deployObjective(1L, 40.7, -74.0));
        MissionRun run = runFor(scenario);

        engine.onTick(satelliteAt(40.7, -74.0, 500_000.0), 1);
        assertEquals(MissionStatus.IN_PROGRESS, run.getStatus());

        engine.onAction(satelliteAt(40.69, -72.12, 500_000.0), MissionAction.PAYLOAD_DEPLOYED);

        assertEquals(MissionStatus.COMPLETED, run.getStatus());
        assertEquals(java.util.Set.of(1L), run.getCompletedObjectiveIds());
    }

    @Test
    void deployingPayloadOutsideTargetOrAltitudeFailsMission() {
        Scenario outside = new Scenario();
        outside.getObjectives().add(deployObjective(1L, 40.7, -74.0));
        MissionRun outsideRun = runFor(outside);
        engine.onAction(satelliteAt(29.5, -95.0, 500_000.0), MissionAction.PAYLOAD_DEPLOYED);

        Scenario tooHigh = new Scenario();
        tooHigh.getObjectives().add(deployObjective(1L, 40.7, -74.0));
        MissionRun tooHighRun = runFor(tooHigh);
        engine.onAction(satelliteAt(40.7, -74.0, 900_000.0), MissionAction.PAYLOAD_DEPLOYED);

        assertEquals(MissionStatus.FAILED, outsideRun.getStatus());
        assertEquals(MissionStatus.FAILED, tooHighRun.getStatus());
    }

    @Test
    void oneDeploymentCompletesOnlyTheObjectiveItMatches() {
        Scenario scenario = new Scenario();
        scenario.getObjectives().add(deployObjective(1L, 40.7, -74.0));
        scenario.getObjectives().add(deployObjective(2L, 51.5, -0.1));
        MissionRun run = runFor(scenario);

        engine.onAction(satelliteAt(51.5, -0.1, 500_000.0), MissionAction.PAYLOAD_DEPLOYED);

        assertAll(
                () -> assertEquals(java.util.Set.of(2L), run.getCompletedObjectiveIds()),
                () -> assertTrue(run.getFailedObjectiveIds().isEmpty()),
                () -> assertEquals(MissionStatus.IN_PROGRESS, run.getStatus()));

        engine.onAction(satelliteAt(40.7, -74.0, 500_000.0), MissionAction.PAYLOAD_DEPLOYED);
        assertEquals(MissionStatus.COMPLETED, run.getStatus());
    }

    @Test
    void finishedMissionsAndSatellitesWithoutMissionsAreIgnored() {
        Scenario scenario = new Scenario();
        scenario.getEvents().add(event(10L, ScenarioEventType.BATTERY_FAILURE, Map.of(),
                ScenarioTriggerType.MISSION_START, Map.of()));
        MissionRun run = runFor(scenario);
        run.setStatus(MissionStatus.COMPLETED);
        Satellite satellite = satelliteAt(0.0, 0.0, 500_000.0);
        satellite.setBatteryLevel(80.0);

        engine.onTick(satellite, 1);
        when(missionRuns.findBySatelliteId(1L)).thenReturn(Optional.empty());
        engine.onTick(satellite, 1);

        assertEquals(80.0, satellite.getBatteryLevel());
        verify(missionRuns, never()).save(any());
    }

    @Test
    void deployingSolarPanelsInsideCheckpointCompletesTheObjective() {
        Scenario scenario = new Scenario();
        scenario.getObjectives().add(solarObjective(1L, 29.3, -86.9));
        MissionRun run = runFor(scenario);
        Satellite satellite = satelliteAt(29.3, -86.9, 500_000.0);
        satellite.setSolarPanelsDeployed(true);

        engine.onAction(satellite, MissionAction.SOLAR_PANELS_TOGGLED);

        assertEquals(MissionStatus.COMPLETED, run.getStatus());
    }

    @Test
    void togglingSolarPanelsOutsideCheckpointOrIntoWrongStateFailsTheObjective() {
        Scenario outside = new Scenario();
        outside.getObjectives().add(solarObjective(1L, 29.3, -86.9));
        MissionRun outsideRun = runFor(outside);
        Satellite farAway = satelliteAt(29.5, -95.0, 500_000.0);
        farAway.setSolarPanelsDeployed(true);
        engine.onAction(farAway, MissionAction.SOLAR_PANELS_TOGGLED);

        Scenario stowed = new Scenario();
        stowed.getObjectives().add(solarObjective(1L, 29.3, -86.9));
        MissionRun stowedRun = runFor(stowed);
        Satellite inZoneButStowed = satelliteAt(29.3, -86.9, 500_000.0);
        inZoneButStowed.setSolarPanelsDeployed(false);
        engine.onAction(inZoneButStowed, MissionAction.SOLAR_PANELS_TOGGLED);

        assertEquals(MissionStatus.FAILED, outsideRun.getStatus());
        assertEquals(MissionStatus.FAILED, stowedRun.getStatus());
    }

    @Test
    void orderedObjectivesCompleteOneAfterAnother() {
        Scenario scenario = orderedSolarThenPayload();
        MissionRun run = runFor(scenario);

        Satellite atCheckpoint = satelliteAt(29.3, -86.9, 500_000.0);
        atCheckpoint.setSolarPanelsDeployed(true);
        engine.onAction(atCheckpoint, MissionAction.SOLAR_PANELS_TOGGLED);
        assertAll(
                () -> assertEquals(java.util.Set.of(1L), run.getCompletedObjectiveIds()),
                () -> assertEquals(MissionStatus.IN_PROGRESS, run.getStatus()));

        engine.onAction(satelliteAt(27.8, -74.8, 500_000.0), MissionAction.PAYLOAD_DEPLOYED);
        assertEquals(MissionStatus.COMPLETED, run.getStatus());
    }

    @Test
    void deployingPayloadBeforeTheEarlierObjectiveFailsTheMission() {
        Scenario scenario = orderedSolarThenPayload();
        MissionRun run = runFor(scenario);

        // Right place for the payload, but the solar panels objective isn't done yet
        engine.onAction(satelliteAt(27.8, -74.8, 500_000.0), MissionAction.PAYLOAD_DEPLOYED);

        assertAll(
                () -> assertEquals(java.util.Set.of(2L), run.getFailedObjectiveIds()),
                () -> assertTrue(run.getCompletedObjectiveIds().isEmpty()),
                () -> assertEquals(MissionStatus.FAILED, run.getStatus()));
    }

    private static Scenario orderedSolarThenPayload() {
        Scenario scenario = new Scenario();
        scenario.setObjectivesInOrder(true);
        scenario.getObjectives().add(solarObjective(1L, 29.3, -86.9));
        scenario.getObjectives().add(deployObjective(2L, 27.8, -74.8));
        return scenario;
    }

    private static ScenarioObjective solarObjective(Long id, double latitude, double longitude) {
        ScenarioObjective objective = new ScenarioObjective();
        objective.setId(id);
        objective.setType(ScenarioObjectiveType.TOGGLE_SOLAR_PANELS);
        objective.setParameters(new HashMap<>(Map.of("latitude", latitude, "longitude", longitude,
                "radiusKm", 300.0, "minAltitude", 450_000.0, "maxAltitude", 600_000.0, "deployed", 1.0)));
        return objective;
    }

    private MissionRun runFor(Scenario scenario) {
        MissionRun run = new MissionRun(1L, scenario);
        when(missionRuns.findBySatelliteId(1L)).thenReturn(Optional.of(run));
        return run;
    }

    private static Satellite satelliteAt(double latitude, double longitude, double altitude) {
        Satellite satellite = new Satellite();
        satellite.setId(1L);
        satellite.setLatitude(latitude);
        satellite.setLongitude(longitude);
        satellite.setAltitude(altitude);
        return satellite;
    }

    private static ScenarioObjective deployObjective(Long id, double latitude, double longitude) {
        ScenarioObjective objective = new ScenarioObjective();
        objective.setId(id);
        objective.setType(ScenarioObjectiveType.DEPLOY_PAYLOAD);
        objective.setParameters(new HashMap<>(Map.of("latitude", latitude, "longitude", longitude,
                "radiusKm", 300.0, "minAltitude", 450_000.0, "maxAltitude", 600_000.0)));
        return objective;
    }

    private static ScenarioEvent event(Long id, ScenarioEventType type, Map<String, Double> parameters,
            ScenarioTriggerType triggerType, Map<String, Double> triggerParameters) {
        ScenarioEvent event = new ScenarioEvent();
        event.setId(id);
        event.setType(type);
        event.setParameters(new HashMap<>(parameters));
        event.setTriggerType(triggerType);
        event.setTriggerParameters(new HashMap<>(triggerParameters));
        return event;
    }
}
