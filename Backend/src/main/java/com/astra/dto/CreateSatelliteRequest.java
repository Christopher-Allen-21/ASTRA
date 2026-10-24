package com.astra.dto;

import com.astra.model.OrbitAltitudeType;
import com.astra.model.OrbitPathType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CreateSatelliteRequest {
    private String name;
    private Double mass;
    private Double batteryLevel;
    private OrbitAltitudeType orbitAltitudeType;
    private OrbitPathType orbitPathType;
    private String launchSite; // name of the ground station the satellite launches from
    private Long scenarioId; // optional
    private Double semiMajorAxis;
    private Double eccentricity;
    private Double inclination;
    private Double argumentOfPerigee;
    private Double raan;
    private Double meanAnomaly;

    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private boolean semiMajorAxisProvided;

    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private boolean eccentricityProvided;

    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private boolean inclinationProvided;

    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private boolean argumentOfPerigeeProvided;

    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private boolean raanProvided;

    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private boolean meanAnomalyProvided;

    private CreateSatelliteRequest(
                String name,
                Double mass,
                OrbitAltitudeType orbitAltitudeType,
                OrbitPathType orbitPathType,
                Double semiMajorAxis,
                Double eccentricity,
                Double inclination,
                Double argumentOfPerigee,
                Double raan,
                Double meanAnomaly) {
        this.name = name;
        this.mass = mass;
        this.orbitAltitudeType = orbitAltitudeType;
        this.orbitPathType = orbitPathType;
        this.semiMajorAxis = semiMajorAxis;
        this.eccentricity = eccentricity;
        this.inclination = inclination;
        this.argumentOfPerigee = argumentOfPerigee;
        this.raan = raan;
        this.meanAnomaly = meanAnomaly;
        this.semiMajorAxisProvided = semiMajorAxis != null;
        this.eccentricityProvided = eccentricity != null;
        this.inclinationProvided = inclination != null;
        this.argumentOfPerigeeProvided = argumentOfPerigee != null;
        this.raanProvided = raan != null;
        this.meanAnomalyProvided = meanAnomaly != null;
    }

    public static CreateSatelliteRequest of(
                String name,
                Double mass,
                OrbitAltitudeType orbitAltitudeType,
                OrbitPathType orbitPathType,
                Double semiMajorAxis,
                Double eccentricity,
                Double inclination,
                Double argumentOfPerigee,
                Double raan,
                Double meanAnomaly) {
        return new CreateSatelliteRequest(name, mass, orbitAltitudeType, orbitPathType, semiMajorAxis,
                        eccentricity, inclination, argumentOfPerigee, raan, meanAnomaly);
    }

    // Custom setters distinguish omitted orbital elements from explicit null values.
    @JsonSetter("semiMajorAxis")
    public void setSemiMajorAxis(Double semiMajorAxis) {
        this.semiMajorAxis = semiMajorAxis;
        this.semiMajorAxisProvided = true;
    }

    @JsonSetter("eccentricity")
    public void setEccentricity(Double eccentricity) {
        this.eccentricity = eccentricity;
        this.eccentricityProvided = true;
    }

    @JsonSetter("inclination")
    public void setInclination(Double inclination) {
        this.inclination = inclination;
        this.inclinationProvided = true;
    }

    @JsonSetter("argumentOfPerigee")
    public void setArgumentOfPerigee(Double argumentOfPerigee) {
        this.argumentOfPerigee = argumentOfPerigee;
        this.argumentOfPerigeeProvided = true;
    }

    @JsonSetter("raan")
    public void setRaan(Double raan) {
        this.raan = raan;
        this.raanProvided = true;
    }

    @JsonSetter("meanAnomaly")
    public void setMeanAnomaly(Double meanAnomaly) {
        this.meanAnomaly = meanAnomaly;
        this.meanAnomalyProvided = true;
    }
}
