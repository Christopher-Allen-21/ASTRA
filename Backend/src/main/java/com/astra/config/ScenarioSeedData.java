package com.astra.config;

import com.astra.model.GroundStation;
import com.astra.model.Scenario;
import com.astra.model.ScenarioEvent;
import com.astra.model.ScenarioEventType;
import com.astra.model.ScenarioObjective;
import com.astra.model.ScenarioObjectiveType;
import com.astra.model.ScenarioTriggerType;
import com.astra.repository.GroundStationRepository;
import com.astra.repository.ScenarioRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;

// Adds an example scenario launching from a Johnson Space Center ground station when no scenarios exist
@Component
public class ScenarioSeedData implements ApplicationRunner {

    private static final String JOHNSON_SPACE_CENTER = "Johnson Space Center";

    private final GroundStationRepository groundStationRepository;
    private final ScenarioRepository scenarioRepository;

    public ScenarioSeedData(GroundStationRepository groundStationRepository, ScenarioRepository scenarioRepository) {
        this.groundStationRepository = groundStationRepository;
        this.scenarioRepository = scenarioRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (scenarioRepository.count() > 0) {
            return;
        }

        GroundStation johnson = groundStationRepository.findAll().stream()
                .filter(station -> JOHNSON_SPACE_CENTER.equals(station.getName()))
                .findFirst()
                .orElseGet(() -> {
                    GroundStation station = new GroundStation();
                    station.setName(JOHNSON_SPACE_CENTER);
                    station.setLatitude(29.5593);
                    station.setLongitude(-95.0900);
                    station.setAltitude(0.0);
                    return groundStationRepository.save(station);
                });
        scenarioRepository.save(texasToNewYork(johnson));
    }

    // A LEO INCLINED orbit from Houston passes over New York City about six minutes after launch
    private static Scenario texasToNewYork(GroundStation johnson) {
        Scenario scenario = new Scenario();
        scenario.setName("Texas Launch: New York Payload Drop");
        scenario.setDescription("Launch from Johnson Space Center into a LEO INCLINED orbit and deploy the payload "
                + "while passing over New York City. Watch out for solar activity on the way.");
        scenario.setLaunchSite(johnson);

        ScenarioObjective deployPayload = new ScenarioObjective();
        deployPayload.setType(ScenarioObjectiveType.DEPLOY_PAYLOAD);
        deployPayload.setDescription("Deploy the payload within 300 km of New York City between 450 and 600 km altitude");
        deployPayload.setParameters(new HashMap<>(Map.of(
                "latitude", 40.7128,
                "longitude", -74.0060,
                "radiusKm", 300.0,
                "minAltitude", 450_000.0,
                "maxAltitude", 600_000.0)));
        scenario.getObjectives().add(deployPayload);

        ScenarioEvent solarFlare = new ScenarioEvent();
        solarFlare.setType(ScenarioEventType.SOLAR_FLARE);
        solarFlare.setDescription("A solar flare retracts the solar panels and drains 30% of the battery");
        solarFlare.setParameters(new HashMap<>(Map.of("batteryLoss", 30.0)));
        solarFlare.setTriggerType(ScenarioTriggerType.ELAPSED_TIME);
        solarFlare.setTriggerParameters(new HashMap<>(Map.of("seconds", 240.0)));
        scenario.getEvents().add(solarFlare);

        return scenario;
    }
}
