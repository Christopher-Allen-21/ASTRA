package com.astra.service;

import com.astra.dto.CreateScenarioRequest;
import com.astra.model.GroundStation;
import com.astra.model.Scenario;
import com.astra.model.ScenarioEventType;
import com.astra.model.ScenarioObjectiveType;
import com.astra.model.ScenarioTriggerType;
import com.astra.repository.GroundStationRepository;
import com.astra.repository.MissionRunRepository;
import com.astra.repository.SatelliteRepository;
import com.astra.repository.ScenarioRepository;
import com.astra.service.scenario.BatteryFailureEventHandler;
import com.astra.service.scenario.DeployPayloadObjectiveHandler;
import com.astra.service.scenario.ScenarioEngine;
import com.astra.service.scenario.ScenarioTriggers;
import com.astra.service.scenario.SolarFlareEventHandler;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ScenarioServiceTest {
    private final ScenarioRepository scenarios = mock(ScenarioRepository.class);
    private final GroundStationRepository groundStations = mock(GroundStationRepository.class);
    private final MissionRunRepository missionRuns = mock(MissionRunRepository.class);
    private final ScenarioEngine engine = new ScenarioEngine(missionRuns, mock(SatelliteRepository.class),
            new ScenarioTriggers(), List.of(new BatteryFailureEventHandler(), new SolarFlareEventHandler()),
            List.of(new DeployPayloadObjectiveHandler()));
    private final ScenarioService service = new ScenarioService(scenarios, groundStations, missionRuns, engine);

    @Test
    void validScenarioIsSavedWithItsLaunchSiteObjectivesAndEvents() {
        GroundStation johnson = new GroundStation();
        johnson.setName("Johnson Space Center");
        when(groundStations.findByNameIgnoreCase("johnson space center")).thenReturn(List.of(johnson));
        when(scenarios.save(any(Scenario.class))).thenAnswer(call -> call.getArgument(0));

        Scenario scenario = service.createScenario(new CreateScenarioRequest("Texas", "Drop a payload", " johnson space center ",
                List.of(new CreateScenarioRequest.Objective(ScenarioObjectiveType.DEPLOY_PAYLOAD, "Over NYC",
                        Map.of("latitude", 40.7, "longitude", -74.0, "radiusKm", 300.0))),
                List.of(new CreateScenarioRequest.Event(ScenarioEventType.BATTERY_FAILURE, "Dead cell",
                        Map.of("batteryLevel", 5.0), ScenarioTriggerType.ALTITUDE_ABOVE,
                        Map.of("altitude", 400_000.0)))));

        assertAll(
                () -> assertSame(johnson, scenario.getLaunchSite()),
                () -> assertEquals(1, scenario.getObjectives().size()),
                () -> assertEquals(300.0, scenario.getObjectives().get(0).getParameters().get("radiusKm")),
                () -> assertEquals(ScenarioTriggerType.ALTITUDE_ABOVE, scenario.getEvents().get(0).getTriggerType()));
    }

    @Test
    void invalidScenarioReportsEveryProblemWithItsPath() {
        when(groundStations.findByNameIgnoreCase("Area 51")).thenReturn(List.of());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.createScenario(new CreateScenarioRequest(" ", null, "Area 51",
                        List.of(new CreateScenarioRequest.Objective(ScenarioObjectiveType.DEPLOY_PAYLOAD, null,
                                Map.of("latitude", 95.0, "longitude", -74.0))),
                        List.of(new CreateScenarioRequest.Event(ScenarioEventType.SOLAR_FLARE, null,
                                Map.of("batteryLoss", 150.0), null, null)))));

        String reason = exception.getReason();
        assertAll(
                () -> assertEquals(400, exception.getStatusCode().value()),
                () -> assertTrue(reason.contains("name is required")),
                () -> assertTrue(reason.contains("launchSite 'Area 51' is not an existing ground station")),
                () -> assertTrue(reason.contains("objectives[0].parameters.latitude must be in the range [-90.0, 90.0]")),
                () -> assertTrue(reason.contains("objectives[0].parameters.radiusKm is required")),
                () -> assertTrue(reason.contains("events[0].parameters.batteryLoss must be in the range [0.0, 100.0]")),
                () -> assertTrue(reason.contains("events[0].triggerType is required")));
        verify(scenarios, never()).save(any());
    }

    @Test
    void ambiguousLaunchSiteNameIsRejected() {
        when(groundStations.findByNameIgnoreCase("Houston"))
                .thenReturn(List.of(new GroundStation(), new GroundStation()));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.createScenario(new CreateScenarioRequest("Texas", null, "Houston", null, null)));

        assertTrue(exception.getReason().contains(
                "launchSite 'Houston' matches 2 ground stations; rename them so the launch site is unambiguous"));
        verify(scenarios, never()).save(any());
    }

    @Test
    void scenarioInUseCannotBeDeleted() {
        when(scenarios.existsById(1L)).thenReturn(true);
        when(missionRuns.existsByScenarioId(1L)).thenReturn(true);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.deleteScenario(1L));

        assertEquals(409, exception.getStatusCode().value());
        verify(scenarios, never()).deleteById(any());
    }
}
