package com.astra.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "ground_stations")
@Getter
@Setter
@NoArgsConstructor
public class GroundStation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "simulation_session_id")
    private SimulationSession simulationSession;

    private Double latitude;

    private Double longitude;

    private Double altitude;
}