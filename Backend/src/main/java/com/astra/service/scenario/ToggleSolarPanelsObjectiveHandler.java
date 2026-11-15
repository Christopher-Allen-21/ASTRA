package com.astra.service.scenario;

import com.astra.model.Satellite;
import com.astra.model.ScenarioObjectiveType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/*
 * Completed by toggling the solar panels into the required state (deployed by default) inside the target
 * region and altitude band. Toggling them anywhere else, or into the wrong state, fails it.
 */
@Component
public class ToggleSolarPanelsObjectiveHandler implements ScenarioObjectiveHandler {

    @Override
    public ScenarioObjectiveType type() {
        return ScenarioObjectiveType.TOGGLE_SOLAR_PANELS;
    }

    @Override
    public List<String> validate(Map<String, Double> parameters) {
        List<String> errors = new ArrayList<>();
        ScenarioParameters.requireRegion(parameters, errors);
        ScenarioParameters.validateAltitudeBand(parameters, errors);
        Double deployed = parameters.get("deployed");
        if (deployed != null && deployed != 0.0 && deployed != 1.0) {
            errors.add("deployed must be 0 (stow) or 1 (deploy)");
        }
        return errors;
    }

    @Override
    public ObjectiveResult evaluate(Satellite satellite, MissionAction action, Map<String, Double> parameters) {
        if (action != MissionAction.SOLAR_PANELS_TOGGLED) {
            return ObjectiveResult.PENDING;
        }
        boolean wantDeployed = parameters.getOrDefault("deployed", 1.0) == 1.0;
        boolean inRightState = Boolean.TRUE.equals(satellite.getSolarPanelsDeployed()) == wantDeployed;
        return inRightState
                && ScenarioParameters.isWithinRegion(satellite, parameters)
                && ScenarioParameters.isWithinAltitudeBand(satellite, parameters)
                ? ObjectiveResult.COMPLETED
                : ObjectiveResult.FAILED;
    }
}
