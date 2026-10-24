package com.astra.service.scenario;

import com.astra.model.Satellite;
import com.astra.model.ScenarioObjectiveType;

import java.util.List;
import java.util.Map;

/**
 * Decides whether one type of scenario objective has been met. To add an objective type, add a
 * ScenarioObjectiveType constant and a Spring bean implementing this interface.
 */
public interface ScenarioObjectiveHandler {

    ScenarioObjectiveType type();

    // Returns a message for each invalid or missing parameter; empty when the parameters are usable
    List<String> validate(Map<String, Double> parameters);

    // Called on every simulation tick and after every mission-relevant command
    ObjectiveResult evaluate(Satellite satellite, MissionAction action, Map<String, Double> parameters);
}
