package com.astra.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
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

    private Double score = 0.0; // total score from completed objectives

    private Boolean isCompleted = false; // true once the run reaches a terminal state

    @Column(name = "finished_at")
    private Instant finishedAt; // timestamp when the run became terminal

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

    public void setStatus(MissionStatus status) {
        if (this.status != null && this.status != MissionStatus.IN_PROGRESS && this.status != status) {
            throw new IllegalStateException("Cannot change a terminal mission run");
        }
        this.status = status;
    }

    // Convenience aliases for callers that use a different terminal-timestamp name.
    public Instant getCompletedAt() {
        return finishedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.finishedAt = completedAt;
    }

    public Instant getTerminalAt() {
        return finishedAt;
    }

    public void setTerminalAt(Instant terminalAt) {
        this.finishedAt = terminalAt;
    }

    public Instant getFinishTime() {
        return finishedAt;
    }

    public void setFinishTime(Instant finishTime) {
        this.finishedAt = finishTime;
    }

    public Instant getFinishTimestamp() {
        return finishedAt;
    }

    public void setFinishTimestamp(Instant finishTimestamp) {
        this.finishedAt = finishTimestamp;
    }

    public Instant getCompletionTime() {
        return finishedAt;
    }

    public void setCompletionTime(Instant completionTime) {
        this.finishedAt = completionTime;
    }

    public Instant getCompletionTimestamp() {
        return finishedAt;
    }

    public void setCompletionTimestamp(Instant completionTimestamp) {
        this.finishedAt = completionTimestamp;
    }

    public Instant getEndTime() {
        return finishedAt;
    }

    public void setEndTime(Instant endTime) {
        this.finishedAt = endTime;
    }

    /**
     * Score formula:
     *  - 100 points for each completed objective.
     *  - 500-point scenario-completion bonus on success.
     *  - Up to 100 additional points proportional to unused time, awarded only on success.
     *  - Failed runs keep objective points but get no success or time bonus.
     */
    public void calculateScore() {
        calculateScore(600.0);
    }

    public void calculateScore(double timeLimitSeconds) {
        if (timeLimitSeconds <= 0.0) {
            timeLimitSeconds = 600.0;
        }
        double objectivePoints = 100.0 * completedObjectiveIds.size();
        boolean success = status == MissionStatus.COMPLETED;
        double successBonus = success ? 500.0 : 0.0;
        double timeBonus = 0.0;
        if (success) {
            double unusedFraction = 1.0 - (elapsedSeconds == null ? 0.0 : elapsedSeconds) / timeLimitSeconds;
            timeBonus = 100.0 * unusedFraction;
            timeBonus = Math.max(0.0, Math.min(100.0, timeBonus));
        }
        score = objectivePoints + successBonus + timeBonus;
        if (status == MissionStatus.COMPLETED || status == MissionStatus.FAILED) {
            isCompleted = true;
            if (finishedAt == null) {
                finishedAt = Instant.now();
            }
        }
    }
}