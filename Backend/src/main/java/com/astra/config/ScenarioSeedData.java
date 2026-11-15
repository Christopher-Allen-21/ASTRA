package com.astra.config;

import com.astra.model.GroundStation;
import com.astra.model.Scenario;
import com.astra.model.ScenarioObjective;
import com.astra.model.ScenarioObjectiveType;
import com.astra.repository.GroundStationRepository;
import com.astra.repository.ScenarioRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/*
 * Creates the pre-made scenarios and their launch sites, and updates existing copies to the current version
 * on startup. Scenarios are seeded in order so their IDs, and therefore their "Scenario #N" numbers, stay stable.
 *
 * Satellites launched in a scenario climb straight up from the launch site for 120 s (mission clock running),
 * then enter a 500 km LEO orbit heading due east, at an inclination raised to the launch site latitude. Target
 * zones are placed along that ground track, inside the 600 s time limit, and above the launch site's horizon
 * so commands can still reach the satellite.
 */
@Component
public class ScenarioSeedData implements ApplicationRunner {

    private static final double MIN_ALTITUDE = 450_000.0;
    private static final double MAX_ALTITUDE = 600_000.0;

    // Scenario #1
    public static final String KENNEDY_SPACE_CENTER = "Kennedy Space Center";
    private static final double KENNEDY_LATITUDE = 28.5729;
    private static final double KENNEDY_LONGITUDE = -80.6490;
    private static final String KENNEDY_SCENARIO_NAME = "Kennedy Launch: Atlantic Payload Drop";
    private static final Set<String> KENNEDY_SCENARIO_NAMES = Set.of(
            KENNEDY_SCENARIO_NAME,
            "Kennedy Launch: LEO Equatorial Payload Deployment");
    private static final double KENNEDY_PAYLOAD_LATITUDE = 26.6;
    private static final double KENNEDY_PAYLOAD_LONGITUDE = -59.8;

    // Scenario #2
    public static final String JOHNSON_SPACE_CENTER = "Johnson Space Center";
    private static final double JOHNSON_LATITUDE = 29.5593;
    private static final double JOHNSON_LONGITUDE = -95.0900;
    private static final String JOHNSON_SCENARIO_NAME = "Johnson Launch: Gulf Power-Up and Atlantic Payload Drop";
    public static final double JOHNSON_SOLAR_LATITUDE = 29.3;
    public static final double JOHNSON_SOLAR_LONGITUDE = -86.9;
    public static final double JOHNSON_SOLAR_RADIUS_KM = 300.0;
    public static final double JOHNSON_PAYLOAD_LATITUDE = 27.8;
    public static final double JOHNSON_PAYLOAD_LONGITUDE = -74.8;
    public static final double JOHNSON_PAYLOAD_RADIUS_KM = 300.0;

    private static final Logger log = LoggerFactory.getLogger(ScenarioSeedData.class);

    private final GroundStationRepository groundStationRepository;
    private final ScenarioRepository scenarioRepository;
    private final JdbcTemplate jdbcTemplate;

    public ScenarioSeedData(GroundStationRepository groundStationRepository, ScenarioRepository scenarioRepository,
            JdbcTemplate jdbcTemplate) {
        this.groundStationRepository = groundStationRepository;
        this.scenarioRepository = scenarioRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        dropStaleObjectiveTypeCheck();

        Scenario kennedy = findOrCreate(KENNEDY_SCENARIO_NAMES);
        scenarioRepository.save(kennedyAtlanticDeployment(kennedy,
                groundStation(KENNEDY_SPACE_CENTER, KENNEDY_LATITUDE, KENNEDY_LONGITUDE)));

        Scenario johnson = findOrCreate(Set.of(JOHNSON_SCENARIO_NAME));
        scenarioRepository.save(johnsonPowerUpAndDeployment(johnson,
                groundStation(JOHNSON_SPACE_CENTER, JOHNSON_LATITUDE, JOHNSON_LONGITUDE)));
    }

    /*
     * Hibernate creates a check constraint listing the objective types that existed when the table was first
     * created, and ddl-auto=update never refreshes it, so databases created before a new type was added reject
     * that type. Dropping it is safe: the enum mapping already limits the values written.
     */
    private void dropStaleObjectiveTypeCheck() {
        try {
            jdbcTemplate.execute("ALTER TABLE IF EXISTS scenario_objectives DROP CONSTRAINT IF EXISTS scenario_objectives_type_check");
        } catch (DataAccessException exception) {
            log.warn("Could not drop scenario_objectives_type_check: {}", exception.getMessage());
        }
    }

    private Scenario findOrCreate(Set<String> names) {
        return scenarioRepository.findAll().stream()
                .filter(scenario -> names.contains(scenario.getName()))
                .findFirst()
                .orElseGet(Scenario::new);
    }

    // Scenario launch sites are shared stations (no simulation session), so free play copies don't count
    private GroundStation groundStation(String name, double latitude, double longitude) {
        return groundStationRepository.findByNameIgnoreCase(name).stream()
                .filter(station -> station.getSimulationSession() == null)
                .findFirst()
                .orElseGet(() -> {
                    GroundStation station = new GroundStation();
                    station.setName(name);
                    station.setLatitude(latitude);
                    station.setLongitude(longitude);
                    station.setAltitude(0.0);
                    return groundStationRepository.save(station);
                });
    }

    private static Scenario kennedyAtlanticDeployment(Scenario scenario, GroundStation kennedy) {
        scenario.setName(KENNEDY_SCENARIO_NAME);
        scenario.setDescription("Launch from Kennedy Space Center into a LEO EQUATORIAL orbit and deploy the payload over the Atlantic Ocean within the specified range.");
        scenario.setLaunchSite(kennedy);
        scenario.setObjectivesInOrder(false);

        List<ScenarioObjective> objectives = objectives(scenario, 1);
        setObjective(objectives.get(0), ScenarioObjectiveType.DEPLOY_PAYLOAD,
                "Deploy the payload within 300 km of the Atlantic drop zone (26.6°N, 59.8°W) between 450 and 600 km altitude",
                zone(KENNEDY_PAYLOAD_LATITUDE, KENNEDY_PAYLOAD_LONGITUDE, 300.0));

        scenario.getEvents().clear();
        return scenario;
    }

    private static Scenario johnsonPowerUpAndDeployment(Scenario scenario, GroundStation johnson) {
        scenario.setName(JOHNSON_SCENARIO_NAME);
        scenario.setDescription("Launch from Johnson Space Center into a LEO EQUATORIAL orbit. Deploy the solar panels "
                + "as the satellite crosses the Gulf of Mexico, then continue along the orbit and deploy the payload "
                + "over the Atlantic Ocean east of the Bahamas. Complete the objectives in order.");
        scenario.setLaunchSite(johnson);
        scenario.setObjectivesInOrder(true);

        List<ScenarioObjective> objectives = objectives(scenario, 2);

        Map<String, Double> solarZone = zone(JOHNSON_SOLAR_LATITUDE, JOHNSON_SOLAR_LONGITUDE, JOHNSON_SOLAR_RADIUS_KM);
        solarZone.put("deployed", 1.0);
        setObjective(objectives.get(0), ScenarioObjectiveType.TOGGLE_SOLAR_PANELS,
                "Deploy the solar panels within 300 km of the Gulf of Mexico checkpoint (29.3°N, 86.9°W) "
                        + "between 450 and 600 km altitude",
                solarZone);
        setObjective(objectives.get(1), ScenarioObjectiveType.DEPLOY_PAYLOAD,
                "Then deploy the payload within 300 km of the Atlantic drop zone (27.8°N, 74.8°W) "
                        + "between 450 and 600 km altitude",
                zone(JOHNSON_PAYLOAD_LATITUDE, JOHNSON_PAYLOAD_LONGITUDE, JOHNSON_PAYLOAD_RADIUS_KM));

        scenario.getEvents().clear();
        return scenario;
    }

    // Resizes the objective list to count, reusing existing objectives so their IDs, and any mission progress
    // recorded against them, stay valid
    private static List<ScenarioObjective> objectives(Scenario scenario, int count) {
        List<ScenarioObjective> objectives = scenario.getObjectives();
        while (objectives.size() < count) {
            objectives.add(new ScenarioObjective());
        }
        objectives.subList(count, objectives.size()).clear();
        return objectives;
    }

    private static void setObjective(ScenarioObjective objective, ScenarioObjectiveType type, String description,
            Map<String, Double> parameters) {
        objective.setType(type);
        objective.setDescription(description);
        objective.setParameters(parameters);
    }

    private static Map<String, Double> zone(double latitude, double longitude, double radiusKm) {
        return new HashMap<>(Map.of(
                "latitude", latitude,
                "longitude", longitude,
                "radiusKm", radiusKm,
                "minAltitude", MIN_ALTITUDE,
                "maxAltitude", MAX_ALTITUDE));
    }
}
