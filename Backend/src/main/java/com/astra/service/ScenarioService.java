package com.astra.service;

import com.astra.dto.CreateScenarioRequest;
import com.astra.model.GroundStation;
import com.astra.model.Scenario;
import com.astra.model.ScenarioEvent;
import com.astra.model.ScenarioObjective;
import com.astra.repository.GroundStationRepository;
import com.astra.repository.MissionRunRepository;
import com.astra.repository.ScenarioRepository;
import com.astra.service.scenario.ScenarioEngine;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class ScenarioService {

    private final ScenarioRepository scenarioRepository;
    private final GroundStationRepository groundStationRepository;
    private final MissionRunRepository missionRunRepository;
    private final ScenarioEngine scenarioEngine;

    public ScenarioService(ScenarioRepository scenarioRepository, GroundStationRepository groundStationRepository, MissionRunRepository missionRunRepository, ScenarioEngine scenarioEngine) {
        this.scenarioRepository = scenarioRepository;
        this.groundStationRepository = groundStationRepository;
        this.missionRunRepository = missionRunRepository;
        this.scenarioEngine = scenarioEngine;
    }

    public List<Scenario> getAllScenarios() {
        return scenarioRepository.findAll();
    }

    public Optional<Scenario> getScenarioById(Long id) {
        return scenarioRepository.findById(id);
    }

    @Transactional
    public Scenario createScenario(CreateScenarioRequest request) {
        List<String> errors = new ArrayList<>();
        if (request.name() == null || request.name().isBlank()) {
            errors.add("name is required");
        }

        Scenario scenario = new Scenario();
        scenario.setName(request.name());
        scenario.setDescription(request.description());
        scenario.setObjectivesInOrder(Boolean.TRUE.equals(request.objectivesInOrder()));

        if (request.launchSite() != null && !request.launchSite().isBlank()) {
            String name = request.launchSite().trim();
            List<GroundStation> matches = groundStationRepository.findByNameIgnoreCase(name);
            if (matches.isEmpty()) {
                errors.add("launchSite '" + name + "' is not an existing ground station");
            } else if (matches.size() > 1) {
                errors.add("launchSite '" + name + "' matches " + matches.size()
                        + " ground stations; rename them so the launch site is unambiguous");
            } else {
                scenario.setLaunchSite(matches.get(0));
            }
        }

        List<CreateScenarioRequest.Objective> objectives = request.objectives() == null ? List.of() : request.objectives();
        for (int index = 0; index < objectives.size(); index++) {
            scenario.getObjectives().add(toObjective(objectives.get(index), "objectives[" + index + "]", errors));
        }

        List<CreateScenarioRequest.Event> events = request.events() == null ? List.of() : request.events();
        for (int index = 0; index < events.size(); index++) {
            scenario.getEvents().add(toEvent(events.get(index), "events[" + index + "]", errors));
        }

        if (!errors.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid scenario: " + String.join("; ", errors));
        }
        return scenarioRepository.save(scenario);
    }

    private ScenarioObjective toObjective(CreateScenarioRequest.Objective request, String path, List<String> errors) {
        ScenarioObjective objective = new ScenarioObjective();
        objective.setType(request.type());
        objective.setDescription(request.description());
        objective.setParameters(copy(request.parameters()));

        if (request.type() == null) {
            errors.add(path + ".type is required");
        } else {
            prefix(path + ".parameters.",
                    scenarioEngine.objectiveHandler(request.type()).validate(objective.getParameters()), errors);
        }
        return objective;
    }

    private ScenarioEvent toEvent(CreateScenarioRequest.Event request, String path, List<String> errors) {
        ScenarioEvent event = new ScenarioEvent();
        event.setType(request.type());
        event.setDescription(request.description());
        event.setParameters(copy(request.parameters()));
        event.setTriggerType(request.triggerType());
        event.setTriggerParameters(copy(request.triggerParameters()));

        if (request.type() == null) {
            errors.add(path + ".type is required");
        } else {
            prefix(path + ".parameters.", scenarioEngine.eventHandler(request.type()).validate(event.getParameters()),
                    errors);
        }
        if (request.triggerType() == null) {
            errors.add(path + ".triggerType is required");
        } else {
            prefix(path + ".triggerParameters.",
                    scenarioEngine.triggers().validate(request.triggerType(), event.getTriggerParameters()), errors);
        }
        return event;
    }

    private static Map<String, Double> copy(Map<String, Double> parameters) {
        return parameters == null ? new HashMap<>() : new HashMap<>(parameters);
    }

    private static void prefix(String path, List<String> messages, List<String> errors) {
        messages.forEach(message -> errors.add(path + message));
    }

    @Transactional
    public boolean deleteScenario(Long id) {
        if (!scenarioRepository.existsById(id)) {
            return false;
        }
        if (missionRunRepository.existsByScenarioId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Scenario " + id + " cannot be deleted while mission history refers to it");
        }
        scenarioRepository.deleteById(id);
        return true;
    }
}
