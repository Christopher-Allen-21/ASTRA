package com.astra.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "contact_windows")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ContactWindow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "ground_station_id", nullable = false)
    private GroundStation groundStation;

    @ManyToOne
    @JoinColumn(name = "satellite_id", nullable = false)
    private Satellite satellite;

    @Column(nullable = false)
    private Instant aosTime; // Acquisition of Signal

    @Column(nullable = false)
    private Instant losTime; // Loss of Signal
    
    @Column(nullable = false)
    private Double maxElevation; 
}