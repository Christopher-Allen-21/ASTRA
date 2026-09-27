package com.astra.demo.service;

/** Stateless, uniform-temperature spherical spacecraft equilibrium model. */
public final class SatelliteTemperatureCalculator {
    public static final double EARTH_RADIUS_METERS = 6_371_000.0;
    private static final double AU_METERS = 149_597_870_700.0;
    private static final double SOLAR_FLUX = 1361.0; // W/m² at 1 AU
    private static final double EARTH_IR_FLUX = 237.0; // W/m² at Earth
    private static final double EARTH_ALBEDO = 0.30;
    private static final double STEFAN_BOLTZMANN = 5.670374419e-8;

    /** Internal heat is watts divided by the entire radiating surface area. */
    public record ThermalProperties(double solarAbsorptivity, double infraredEmissivity,
                                    double internalHeatWattsPerSquareMeter) {
        public ThermalProperties {
            requireRange("solarAbsorptivity", solarAbsorptivity, 0, 1);
            requireRange("infraredEmissivity", infraredEmissivity, 1e-6, 1);
            requireRange("internalHeatWattsPerSquareMeter", internalHeatWattsPerSquareMeter, 0, 1e6);
        }

        public static ThermalProperties defaults() {
            return new ThermalProperties(0.6, 0.8, 0.0);
        }
    }

    /** Absorbed fluxes are averaged over the entire spacecraft surface, in W/m². */
    public record Result(double temperatureKelvin, double temperatureCelsius,
                         boolean eclipsed, double solarHeating, double albedoHeating,
                         double earthInfraredHeating, double internalHeating) {}

    /**
     * @param altitudeMeters height above a spherical Earth (not geodetic altitude)
     * @param earthSunAngleDegrees angle at Earth's center between the satellite and Sun:
     *                             0 = noon, 90 = terminator, 180 = midnight
     * @param earthSunDistanceMeters Earth-center to Sun-center distance
     * Uses a point Sun and spherical Earth; partial eclipses are not modeled.
     */
    public Result calculate(double altitudeMeters, double earthSunAngleDegrees,
                            double earthSunDistanceMeters, ThermalProperties properties) {
        requireRange("altitudeMeters", altitudeMeters, Double.MIN_VALUE, 1e9);
        requireRange("earthSunAngleDegrees", earthSunAngleDegrees, 0, 180);
        requireRange("earthSunDistanceMeters", earthSunDistanceMeters, 1e10, 1e13);
        if (properties == null) throw new IllegalArgumentException("thermal properties are required");

        double radius = EARTH_RADIUS_METERS + altitudeMeters;
        double angle = Math.toRadians(earthSunAngleDegrees);
        double x = radius * Math.cos(angle);
        double y = radius * Math.sin(angle);
        // Sun at (distance, 0); closest point on the satellite-to-Sun segment.
        double dx = earthSunDistanceMeters - x;
        double dy = -y;
        double distanceSquared = dx * dx + dy * dy;
        double t = -(x * dx + y * dy) / distanceSquared;
        double closestX = x + t * dx;
        double closestY = y + t * dy;
        boolean eclipsed = t > 0 && t < 1 && Math.hypot(closestX, closestY) <= EARTH_RADIUS_METERS;

        double sunlight = SOLAR_FLUX * AU_METERS * AU_METERS / distanceSquared;
        // A sphere intercepts sunlight across one quarter of its total surface area.
        double solar = eclipsed ? 0 : properties.solarAbsorptivity() * sunlight / 4;
        double ratio = EARTH_RADIUS_METERS / radius;
        // Earth solid angle divided by 4π; rationalized to avoid cancellation.
        double viewFactor = ratio * ratio / (2 * (1 + Math.sqrt(1 - ratio * ratio)));
        double infrared = properties.infraredEmissivity() * EARTH_IR_FLUX * viewFactor;
        // Local dayside approximation; ignores reflected light from distant lit regions.
        double earthSunFlux = SOLAR_FLUX * Math.pow(AU_METERS / earthSunDistanceMeters, 2);
        double albedo = properties.solarAbsorptivity() * EARTH_ALBEDO * earthSunFlux
                * viewFactor * Math.max(0, Math.cos(angle));
        double internal = properties.internalHeatWattsPerSquareMeter();
        double kelvin = Math.pow((solar + infrared + albedo + internal)
                / (properties.infraredEmissivity() * STEFAN_BOLTZMANN), 0.25);
        return new Result(kelvin, kelvin - 273.15, eclipsed, solar, albedo, infrared, internal);
    }

    public Result calculate(double altitudeMeters, double earthSunAngleDegrees) {
        return calculate(altitudeMeters, earthSunAngleDegrees, AU_METERS, ThermalProperties.defaults());
    }

    private static void requireRange(String name, double value, double min, double max) {
        if (!Double.isFinite(value) || value < min || value > max) {
            throw new IllegalArgumentException(name + " must be finite and between " + min + " and " + max);
        }
    }
}
