package com.astra.service.scenario;

import com.astra.model.Satellite;
import com.astra.model.ScenarioObjectiveType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// Completed by deploying the payload inside the target region and altitude band; deploying it anywhere else fails it
@Component
public class DeployPayloadObjectiveHandler implements ScenarioObjectiveHandler {

    @Override
    public ScenarioObjectiveType type() {
        return ScenarioObjectiveType.DEPLOY_PAYLOAD;
    }

    @Override
    public List<String> validate(Map<String, Double> parameters) {
        List<String> errors = new ArrayList<>();
        ScenarioParameters.requireRegion(parameters, errors);
        ScenarioParameters.optionalInRange(parameters, "minAltitude", 0.0, Double.MAX_VALUE, errors);
        ScenarioParameters.optionalInRange(parameters, "maxAltitude", 0.0, Double.MAX_VALUE, errors);
        if (parameters.containsKey("minAltitude") && parameters.containsKey("maxAltitude")
                && parameters.get("minAltitude") > parameters.get("maxAltitude")) {
            errors.add("minAltitude must not be greater than maxAltitude");
        }
        return errors;
    }

    @Override
    public ObjectiveResult evaluate(Satellite satellite, MissionAction action, Map<String, Double> parameters) {
        if (action != MissionAction.PAYLOAD_DEPLOYED) {
            return ObjectiveResult.PENDING;
        }
        return ScenarioParameters.isWithinRegion(satellite, parameters) && isWithinAltitudeBand(satellite, parameters)
                ? ObjectiveResult.COMPLETED
                : ObjectiveResult.FAILED;
    }

    private boolean isWithinAltitudeBand(Satellite satellite, Map<String, Double> parameters) {
        Double altitude = satellite.getAltitude();
        if (altitude == null) {
            return !parameters.containsKey("minAltitude") && !parameters.containsKey("maxAltitude");
        }
        return altitude >= parameters.getOrDefault("minAltitude", Double.NEGATIVE_INFINITY)
                && altitude <= parameters.getOrDefault("maxAltitude", Double.POSITIVE_INFINITY);
    }
}
