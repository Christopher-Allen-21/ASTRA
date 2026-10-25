package com.astra.service.scenario;

import com.astra.model.Satellite;
import com.astra.model.ScenarioEventType;

import java.util.List;
import java.util.Map;

/**
 * Applies one type of scenario event to a satellite. To add an event type, add a ScenarioEventType
 * constant and a Spring bean implementing this interface.
 */
public interface ScenarioEventHandler {

    ScenarioEventType type();

    // Returns a message for each invalid or missing parameter; empty when the parameters are usable
    default List<String> validate(Map<String, Double> parameters) {
        return List.of();
    }

    void apply(Satellite satellite, Map<String, Double> parameters);
}
