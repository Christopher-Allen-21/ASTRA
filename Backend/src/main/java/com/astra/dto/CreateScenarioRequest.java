package com.astra.dto;

import com.astra.model.ScenarioEventType;
import com.astra.model.ScenarioObjectiveType;
import com.astra.model.ScenarioTriggerType;

import java.util.List;
import java.util.Map;

public record CreateScenarioRequest(
    String name,
    String description,
    String launchSite, // optional ground station name; when set, satellites flying this scenario must launch from it
    List<Objective> objectives,
    List<Event> events) {

    public record Objective(
        ScenarioObjectiveType type,
        String description,
        Map<String, Double> parameters) {
    }

    public record Event(
        ScenarioEventType type,
        String description,
        Map<String, Double> parameters,
        ScenarioTriggerType triggerType,
        Map<String, Double> triggerParameters) {
    }
}
