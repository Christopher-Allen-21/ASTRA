package com.astra.demo.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "satellites")
@Getter
@Setter
public class Satellite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    private Double mass;

    private Double altitude;

    private Double velocity; // really Speed as no direction included

    private Double latitude;

    private Double longitude;

    private Double batteryLevel;

    private Double temperature;

    private Boolean payloadDeployed = false;

    private Boolean solarPanelsDeployed = false;

    public Satellite() {
    }

    public Satellite(
            String name,
            Double mass,
            Double altitude,
            Double velocity) {

        this.name = name;
        this.mass = mass;
        this.altitude = altitude;
        this.velocity = velocity;
    }
}