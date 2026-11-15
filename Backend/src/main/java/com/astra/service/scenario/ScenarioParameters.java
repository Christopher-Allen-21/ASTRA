package com.astra.service.scenario;

import com.astra.model.Satellite;

import java.util.List;
import java.util.Map;

// Shared parameter validation and geographic checks for scenario handlers and triggers
public final class ScenarioParameters {

    private static final double EARTH_MEAN_RADIUS_KM = 6_371.0;

    private ScenarioParameters() {
    }

    public static void requireInRange(Map<String, Double> parameters, String name, double minimum, double maximum, List<String> errors) {
        Double value = parameters.get(name);
        if (value == null) {
            errors.add(name + " is required");
        } else if (!Double.isFinite(value) || value < minimum || value > maximum) {
            errors.add(name + " must be in the range [" + minimum + ", " + maximum + "]");
        }
    }

    public static void optionalInRange(Map<String, Double> parameters, String name, double minimum, double maximum, List<String> errors) {
        if (parameters.containsKey(name)) {
            requireInRange(parameters, name, minimum, maximum, errors);
        }
    }

    // latitude, longitude and radiusKm describe a circle on Earth's surface
    public static void requireRegion(Map<String, Double> parameters, List<String> errors) {
        requireInRange(parameters, "latitude", -90.0, 90.0, errors);
        requireInRange(parameters, "longitude", -180.0, 180.0, errors);
        requireInRange(parameters, "radiusKm", 0.0, Math.PI * EARTH_MEAN_RADIUS_KM, errors);
    }

    public static boolean isWithinRegion(Satellite satellite, Map<String, Double> parameters) {
        if (satellite.getLatitude() == null || satellite.getLongitude() == null) {
            return false;
        }
        return groundDistanceKm(satellite.getLatitude(), satellite.getLongitude(),
                parameters.get("latitude"), parameters.get("longitude")) <= parameters.get("radiusKm");
    }

    // Optional minAltitude/maxAltitude (meters) bound the satellite's altitude
    public static void validateAltitudeBand(Map<String, Double> parameters, List<String> errors) {
        optionalInRange(parameters, "minAltitude", 0.0, Double.MAX_VALUE, errors);
        optionalInRange(parameters, "maxAltitude", 0.0, Double.MAX_VALUE, errors);
        if (parameters.containsKey("minAltitude") && parameters.containsKey("maxAltitude")
                && parameters.get("minAltitude") > parameters.get("maxAltitude")) {
            errors.add("minAltitude must not be greater than maxAltitude");
        }
    }

    public static boolean isWithinAltitudeBand(Satellite satellite, Map<String, Double> parameters) {
        Double altitude = satellite.getAltitude();
        if (altitude == null) {
            return !parameters.containsKey("minAltitude") && !parameters.containsKey("maxAltitude");
        }
        return altitude >= parameters.getOrDefault("minAltitude", Double.NEGATIVE_INFINITY)
                && altitude <= parameters.getOrDefault("maxAltitude", Double.POSITIVE_INFINITY);
    }

    // Great-circle distance between two points, using the haversine formula
    public static double groundDistanceKm(double latitude1, double longitude1, double latitude2, double longitude2) {
        double deltaLatitude = Math.toRadians(latitude2 - latitude1);
        double deltaLongitude = Math.toRadians(longitude2 - longitude1);
        double a = Math.pow(Math.sin(deltaLatitude / 2), 2)
                + Math.cos(Math.toRadians(latitude1)) * Math.cos(Math.toRadians(latitude2))
                * Math.pow(Math.sin(deltaLongitude / 2), 2);
        return 2 * EARTH_MEAN_RADIUS_KM * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }
}
