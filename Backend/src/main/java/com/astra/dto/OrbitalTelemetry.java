package com.astra.dto;

import com.astra.model.Satellite;

public record OrbitalTelemetry(
    Long id, 
    Double latitude, // degrees
    Double longitude, // degrees
    Double altitude, // meters                 
    Double velocity, // m/s
    Double temperature, // Celsius
    Double batteryLevel, 
    Boolean payloadDeployed, 
    Boolean solarPanelsDeployed) {

    public static OrbitalTelemetry from(Satellite satellite) {
        return new OrbitalTelemetry(satellite.getId(), satellite.getLatitude(), satellite.getLongitude(),
                satellite.getAltitude(), satellite.getVelocity(), satellite.getTemperature(),
                satellite.getBatteryLevel(), satellite.getPayloadDeployed(), satellite.getSolarPanelsDeployed());
    }

}
