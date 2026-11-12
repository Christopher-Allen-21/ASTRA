package com.astra.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

// One satellite's progress through a scenario
@Entity
@Table(name = "mission_runs")
@Getter
@Setter
@NoArgsConstructor
public class MissionRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private Long satelliteId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "scenario_id")
    private Scenario scenario;

    @Enumerated(EnumType.STRING)
    private MissionStatus status = MissionStatus.IN_PROGRESS;

    private Double elapsedSeconds = 0.0; // simulation seconds since the mission started

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "mission_run_completed_objectives", joinColumns = @JoinColumn(name = "mission_run_id"))
    @Column(name = "objective_id")
    private Set<Long> completedObjectiveIds = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "mission_run_failed_objectives", joinColumns = @JoinColumn(name = "mission_run_id"))
    @Column(name = "objective_id")
    private Set<Long> failedObjectiveIds = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "mission_run_triggered_events", joinColumns = @JoinColumn(name = "mission_run_id"))
    @Column(name = "event_id")
    private Set<Long> triggeredEventIds = new HashSet<>();

    public MissionRun(Long satelliteId, Scenario scenario) {
        this(satelliteId, null, scenario);
    }

    public MissionRun(Long satelliteId, User user, Scenario scenario) {
        this.satelliteId = satelliteId;
        this.user = user;
        this.scenario = scenario;
    }
}
