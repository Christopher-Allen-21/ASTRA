package com.astra.service.scenario;

import com.astra.model.Satellite;
import com.astra.model.ScenarioEventType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class SolarFlareEventHandler implements ScenarioEventHandler {

    @Override
    public ScenarioEventType type() {
        return ScenarioEventType.SOLAR_FLARE;
    }

    @Override
    public List<String> validate(Map<String, Double> parameters) {
        List<String> errors = new ArrayList<>();
        ScenarioParameters.optionalInRange(parameters, "batteryLoss", 0.0, 100.0, errors);
        return errors;
    }

    // The flare knocks out the solar panels and drains part of the battery
    @Override
    public void apply(Satellite satellite, Map<String, Double> parameters) {
        double batteryLevel = satellite.getBatteryLevel() == null ? 100.0 : satellite.getBatteryLevel();
        satellite.setBatteryLevel(Math.max(0.0, batteryLevel - parameters.getOrDefault("batteryLoss", 50.0)));
        satellite.setSolarPanelsDeployed(false);
    }
}
