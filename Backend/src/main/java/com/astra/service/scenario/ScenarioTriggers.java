package com.astra.service.scenario;

import com.astra.model.Satellite;
import com.astra.model.ScenarioTriggerType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class ScenarioTriggers {

    public List<String> validate(ScenarioTriggerType type, Map<String, Double> parameters) {
        List<String> errors = new ArrayList<>();
        switch (type) {
            case MISSION_START -> {
            }
            case ELAPSED_TIME -> ScenarioParameters.requireInRange(parameters, "seconds", 0.0, Double.MAX_VALUE, errors);
            case ALTITUDE_ABOVE, ALTITUDE_BELOW ->
                    ScenarioParameters.requireInRange(parameters, "altitude", 0.0, Double.MAX_VALUE, errors);
            case WITHIN_REGION -> ScenarioParameters.requireRegion(parameters, errors);
        }
        return errors;
    }

    public boolean isMet(ScenarioTriggerType type, Map<String, Double> parameters, Satellite satellite, double elapsedSeconds) {
        return switch (type) {
            case MISSION_START -> true;
            case ELAPSED_TIME -> elapsedSeconds >= parameters.get("seconds");
            case ALTITUDE_ABOVE -> satellite.getAltitude() != null && satellite.getAltitude() >= parameters.get("altitude");
            case ALTITUDE_BELOW -> satellite.getAltitude() != null && satellite.getAltitude() <= parameters.get("altitude");
            case WITHIN_REGION -> ScenarioParameters.isWithinRegion(satellite, parameters);
        };
    }
}
