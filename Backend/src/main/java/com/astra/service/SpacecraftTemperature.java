package com.astra.service;

import com.astra.demo.service.SatelliteTemperatureCalculator;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.orekit.bodies.CelestialBodyFactory;
import org.orekit.propagation.SpacecraftState;

/** Bridges propagated Orekit geometry to the equilibrium thermal model. */
public final class SpacecraftTemperature {
    private static final SatelliteTemperatureCalculator CALCULATOR = new SatelliteTemperatureCalculator();

    private SpacecraftTemperature() {}

    public static double celsius(SpacecraftState state) {
        Vector3D position = state.getPosition();
        Vector3D sun = CelestialBodyFactory.getSun().getPosition(state.getDate(), state.getFrame());
        return CALCULATOR.calculate(
                position.getNorm() - SatelliteTemperatureCalculator.EARTH_RADIUS_METERS,
                Math.toDegrees(Vector3D.angle(position, sun)),
                sun.getNorm(),
                SatelliteTemperatureCalculator.ThermalProperties.defaults()).temperatureCelsius();
    }
}
