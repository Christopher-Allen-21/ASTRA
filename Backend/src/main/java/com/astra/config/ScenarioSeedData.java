package com.astra.config;

import com.astra.model.GroundStation;
import com.astra.model.Scenario;
import com.astra.model.ScenarioObjective;
import com.astra.model.ScenarioObjectiveType;
import com.astra.repository.GroundStationRepository;
import com.astra.repository.ScenarioRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

// Adds an example scenario launching from a Kennedy Space Center ground station when no scenarios exist
@Component
public class ScenarioSeedData implements ApplicationRunner {

    private static final String KENNEDY_SPACE_CENTER = "Kennedy Space Center";
    private static final double KENNEDY_LATITUDE = 28.5729;
    private static final double KENNEDY_LONGITUDE = -80.6490;

    private static final String SCENARIO_NAME = "Kennedy Launch: Atlantic Payload Drop";

    private static final double TARGET_LATITUDE = 26.6;
    private static final double TARGET_LONGITUDE = -59.8;

    // Names this scenario has been seeded under; existing copies are updated to the current version on startup
    private static final Set<String> SEEDED_SCENARIO_NAMES = Set.of(
            SCENARIO_NAME,
            "Kennedy Launch: LEO Equatorial Payload Deployment");

    private final GroundStationRepository groundStationRepository;
    private final ScenarioRepository scenarioRepository;

    public ScenarioSeedData(GroundStationRepository groundStationRepository, ScenarioRepository scenarioRepository) {
        this.groundStationRepository = groundStationRepository;
        this.scenarioRepository = scenarioRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Scenario seededScenario = scenarioRepository.findAll().stream()
                .filter(scenario -> SEEDED_SCENARIO_NAMES.contains(scenario.getName()))
                .findFirst()
                .orElse(null);
        if (seededScenario == null && scenarioRepository.count() > 0) {
            return;
        }
        scenarioRepository.save(kennedyAtlanticDeployment(
                seededScenario == null ? new Scenario() : seededScenario, kennedySpaceCenter()));
    }

    private GroundStation kennedySpaceCenter() {
        return groundStationRepository.findByNameIgnoreCase(KENNEDY_SPACE_CENTER).stream()
                .findFirst()
                .orElseGet(() -> {
                    GroundStation station = new GroundStation();
                    station.setName(KENNEDY_SPACE_CENTER);
                    station.setLatitude(KENNEDY_LATITUDE);
                    station.setLongitude(KENNEDY_LONGITUDE);
                    station.setAltitude(0.0);
                    return groundStationRepository.save(station);
                });
    }

    /*
     * Satellites currently climbs straight up from the launch site and enter LEO directly above it with an EQUATORIAL orbit
     */
    private static Scenario kennedyAtlanticDeployment(Scenario scenario, GroundStation kennedy) {
        scenario.setName(SCENARIO_NAME);
        scenario.setDescription("Launch from Kennedy Space Center into a LEO EQUATORIAL orbit and deploy the payload over the Atlantic Ocean within the specified range.");
        scenario.setLaunchSite(kennedy);

        // Reuse the existing objective so its ID, and any mission progress recorded against it, stays valid
        if (scenario.getObjectives().isEmpty()) {
            scenario.getObjectives().add(new ScenarioObjective());
        }
        scenario.getObjectives().subList(1, scenario.getObjectives().size()).clear();
        ScenarioObjective deployPayload = scenario.getObjectives().get(0);
        deployPayload.setType(ScenarioObjectiveType.DEPLOY_PAYLOAD);
        deployPayload.setDescription("Deploy the payload within 300 km of the Atlantic drop zone (26.6°N, 59.8°W) "
                + "between 450 and 600 km altitude");
        deployPayload.setParameters(new HashMap<>(Map.of(
                "latitude", TARGET_LATITUDE,
                "longitude", TARGET_LONGITUDE,
                "radiusKm", 300.0,
                "minAltitude", 450_000.0,
                "maxAltitude", 600_000.0)));

        scenario.getEvents().clear();

        return scenario;
    }
}
