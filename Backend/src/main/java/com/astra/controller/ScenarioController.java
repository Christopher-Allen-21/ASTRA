package com.astra.controller;

import com.astra.dto.CreateScenarioRequest;
import com.astra.model.MissionRun;
import com.astra.model.Scenario;
import com.astra.service.ScenarioService;
import com.astra.service.scenario.ScenarioEngine;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ScenarioController {

    private final ScenarioService scenarioService;
    private final ScenarioEngine scenarioEngine;

    public ScenarioController(ScenarioService scenarioService, ScenarioEngine scenarioEngine) {
        this.scenarioService = scenarioService;
        this.scenarioEngine = scenarioEngine;
    }

    @GetMapping("/scenarios")
    public List<Scenario> getAllScenarios() {
        return scenarioService.getAllScenarios();
    }

    @GetMapping("/scenarios/{id}")
    public ResponseEntity<Scenario> getScenarioById(@PathVariable Long id) {

        return scenarioService.getScenarioById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/scenarios/{id}/debrief")
    public ResponseEntity<MissionDebriefResponse> getScenarioDebrief(Authentication authentication, @PathVariable UUID sessionId) {
        return missionDebriefService.getMissionDebrief(sessionId, (UUID) authentication.getPrincipal())
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/scenarios")
    public ResponseEntity<Scenario> createScenario(@RequestBody CreateScenarioRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED).body(scenarioService.createScenario(request));
    }

    @DeleteMapping("/scenarios/{id}")
    public ResponseEntity<Void> deleteScenario(@PathVariable Long id) {

        if (!scenarioService.deleteScenario(id)) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.noContent().build();
    }

    // Progress of the scenario a satellite is flying
    @GetMapping("/satellites/{satelliteId}/mission")
    public ResponseEntity<MissionRun> getMission(@PathVariable Long satelliteId) {

        return scenarioEngine.getMission(satelliteId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleRequestError(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode())
                .body(Map.of("message", exception.getReason() == null ? "Request failed" : exception.getReason()));
    }
}
