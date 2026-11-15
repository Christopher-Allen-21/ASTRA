package com.astra.model;

// Goals the user must accomplish during a scenario. Each type has a ScenarioObjectiveHandler.
public enum ScenarioObjectiveType {
    DEPLOY_PAYLOAD, // latitude, longitude, radiusKm; optional minAltitude, maxAltitude (meters)
    TOGGLE_SOLAR_PANELS // latitude, longitude, radiusKm; optional minAltitude, maxAltitude (meters), deployed (1 = deploy, 0 = stow; default 1)
}
