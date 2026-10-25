package com.astra.model;

// Things that happen to the satellite during a scenario. Each type has a ScenarioEventHandler.
public enum ScenarioEventType {
    BATTERY_FAILURE, // batteryLevel: percentage the battery drops to (default 50)
    SOLAR_FLARE // batteryLoss: percentage points of charge lost (default 50)
}
