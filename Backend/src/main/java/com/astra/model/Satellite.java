package com.astra.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "satellites")
@Getter
@Setter
@NoArgsConstructor
public class Satellite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private Double mass;
    private Double payloadMass;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "simulation_session_id")
    private SimulationSession simulationSession;

    @Enumerated(EnumType.STRING)
    private OrbitAltitudeType orbitAltitudeType;

    @Enumerated(EnumType.STRING)
    private OrbitPathType orbitPathType;

    // Ground station the satellite launched from; the orbit is oriented so it starts directly above it
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "launch_site_id")
    private GroundStation launchSite;

    @Column(name = "last_simulation_date_utc")
    private String lastSimulationDateUtc;

    public String getLastSimulationDateUtc() {
        return lastSimulationDateUtc;
    }

    public void setLastSimulationDateUtc(String lastSimulationDateUtc) {
        this.lastSimulationDateUtc = lastSimulationDateUtc;
    }

    /* 
    
        NOTE: 
        
        OreKit internally uses radians and SI units 

        For human user comfort/familiarity, we will use degrees for angles and meters for distances in the database and API. 
        Conversion to radians and SI units will be handled in the service layer when interacting with OreKit.
    
    */

    // Orbital elements
    private Double semiMajorAxis; // meters
    private Double eccentricity; // unitless
    private Double inclination; // degrees
    private Double argumentOfPerigee; // degrees
    private Double raan; // degrees
    private Double meanAnomaly; // degrees

    // Current dynamic state
    private Double latitude; // degrees
    private Double longitude; // degrees
    private Double altitude; // meters
    private Double velocity; // really Speed as no direction included

    // Satellite state
    private Boolean payloadDeployed = false;
    private Boolean solarPanelsDeployed = false;
    private Double temperature; // degrees Celsius
    private Double batteryLevel = 100.0; // percentage
    private Double fuelLevel = 100.0; // percentage
    @Enumerated(EnumType.STRING)
    private PowerSource activePowerSource = PowerSource.BATTERY;

}