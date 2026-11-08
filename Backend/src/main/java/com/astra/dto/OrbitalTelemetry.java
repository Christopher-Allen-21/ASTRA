package com.astra.dto;

import java.util.List;

import com.astra.model.Satellite;
import com.astra.model.OrbitAltitudeType;
import com.astra.model.OrbitPathType;
import com.astra.model.PowerSource;

public record OrbitalTelemetry(
    Long id,
    String name,
    Double mass,
    OrbitAltitudeType orbitAltitudeType,
    OrbitPathType orbitPathType,
    Double semiMajorAxis, // meters
    Double eccentricity,
    Double inclination, // degrees
    Double argumentOfPerigee, // degrees
    Double raan, // degrees
    Double meanAnomaly, // degrees
    Double latitude, // degrees
    Double longitude, // degrees
    Double altitude, // meters
    Double velocity, // m/s (speed)
    Double temperature, // Celsius
    Double batteryLevel, // percent
    Double fuelLevel, // percent
    PowerSource activePowerSource,
    Boolean payloadDeployed,
    Boolean solarPanelsDeployed,
    List<OrbitPathPoint> orbitPath) {

    public static OrbitalTelemetry from(Satellite satellite) {
        return from(satellite, List.of());
    }

    public static OrbitalTelemetry from(Satellite satellite, List<OrbitPathPoint> orbitPath) {
        return new OrbitalTelemetry(
                satellite.getId(), 
                satellite.getName(), 
                satellite.getMass(),
                satellite.getOrbitAltitudeType(), 
                satellite.getOrbitPathType(),
                satellite.getSemiMajorAxis(), 
                satellite.getEccentricity(),
                satellite.getInclination(), 
                satellite.getArgumentOfPerigee(),
                satellite.getRaan(), 
                satellite.getMeanAnomaly(),
                satellite.getLatitude(), 
                satellite.getLongitude(), 
                satellite.getAltitude(),
                satellite.getVelocity(), 
                satellite.getTemperature(), 
                satellite.getBatteryLevel(),
                satellite.getFuelLevel(),
                satellite.getActivePowerSource(),
                satellite.getPayloadDeployed(),
                satellite.getSolarPanelsDeployed(),
                List.copyOf(orbitPath)
            );
    }
}
