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
        ScenarioParameters.validateAltitudeBand(parameters, errors);
        return errors;
    }

    @Override
    public ObjectiveResult evaluate(Satellite satellite, MissionAction action, Map<String, Double> parameters) {
        if (action != MissionAction.PAYLOAD_DEPLOYED) {
            return ObjectiveResult.PENDING;
        }
        return ScenarioParameters.isWithinRegion(satellite, parameters) && ScenarioParameters.isWithinAltitudeBand(satellite, parameters)
                ? ObjectiveResult.COMPLETED
                : ObjectiveResult.FAILED;
    }
}
