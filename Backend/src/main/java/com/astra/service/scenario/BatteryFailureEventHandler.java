package com.astra.service.scenario;

import com.astra.model.Satellite;
import com.astra.model.ScenarioEventType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class BatteryFailureEventHandler implements ScenarioEventHandler {

    @Override
    public ScenarioEventType type() {
        return ScenarioEventType.BATTERY_FAILURE;
    }

    @Override
    public List<String> validate(Map<String, Double> parameters) {
        List<String> errors = new ArrayList<>();
        ScenarioParameters.optionalInRange(parameters, "batteryLevel", 0.0, 100.0, errors);
        return errors;
    }

    @Override
    public void apply(Satellite satellite, Map<String, Double> parameters) {
        satellite.setBatteryLevel(parameters.getOrDefault("batteryLevel", 50.0));
    }
}
