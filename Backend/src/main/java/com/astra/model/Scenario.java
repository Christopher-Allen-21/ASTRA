package com.astra.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "scenarios")
@Getter
@Setter
@NoArgsConstructor
public class Scenario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Column(length = 2000)
    private String description;

    // When true, objectives must be completed in list order; acting on a later objective early fails it.
    // Nullable so existing rows read as false after the column is added.
    @Column(name = "objectives_in_order")
    private Boolean objectivesInOrder = false;

    // Satellites flying this scenario must launch from this ground station
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "launch_site_id")
    private GroundStation launchSite;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "scenario_id")
    @OrderColumn(name = "sort_order")
    private List<ScenarioObjective> objectives = new ArrayList<>();

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "scenario_id")
    @OrderColumn(name = "sort_order")
    private List<ScenarioEvent> events = new ArrayList<>();
}
