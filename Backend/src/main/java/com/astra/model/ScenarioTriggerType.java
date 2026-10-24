package com.astra.model;

// Conditions that decide when a scenario event fires. Parameters are read from the event's triggerParameters.
public enum ScenarioTriggerType {
    MISSION_START, // fires on the first simulation tick
    ELAPSED_TIME, // seconds: simulation seconds since the mission started
    ALTITUDE_ABOVE, // altitude: meters
    ALTITUDE_BELOW, // altitude: meters
    WITHIN_REGION // latitude, longitude: degrees; radiusKm: kilometers
}
