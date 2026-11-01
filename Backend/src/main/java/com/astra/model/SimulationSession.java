package com.astra.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "simulation_sessions")
public class SimulationSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SimulationMode mode; // FREE_PLAY or SCENARIO

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SimulationStatus status; // ACTIVE, PAUSED, COMPLETED

    // Tracks the exact Orekit AbsoluteDate (ISO-8601 string) when paused
    @Column(name = "current_simulation_time_utc")
    private String currentSimulationTimeUtc;

    @Column(name = "time_scale_multiplier", nullable = false)
    private double timeScaleMultiplier = 1.0;

    // Null if FREE_PLAY; populated if mode == SCENARIO
    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn(name = "mission_run_id")
    private MissionRun missionRun;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // Required no-arg constructor for JPA
    public SimulationSession() {
    }

    public SimulationSession(User user, SimulationMode mode, SimulationStatus status) {
        this.user = user;
        this.mode = mode;
        this.status = status;
        this.currentSimulationTimeUtc = Instant.now().toString();
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.currentSimulationTimeUtc == null) {
            this.currentSimulationTimeUtc = now.toString();
        }
        if (this.status == null) {
            this.status = SimulationStatus.ACTIVE;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    // =========================================================================
    // Getters and Setters
    // =========================================================================

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public SimulationMode getMode() {
        return mode;
    }

    public void setMode(SimulationMode mode) {
        this.mode = mode;
    }

    public SimulationStatus getStatus() {
        return status;
    }

    public void setStatus(SimulationStatus status) {
        this.status = status;
    }

    public String getCurrentSimulationTimeUtc() {
        return currentSimulationTimeUtc;
    }

    public void setCurrentSimulationTimeUtc(String currentSimulationTimeUtc) {
        this.currentSimulationTimeUtc = currentSimulationTimeUtc;
    }

    public double getTimeScaleMultiplier() {
        return timeScaleMultiplier;
    }

    public void setTimeScaleMultiplier(double timeScaleMultiplier) {
        this.timeScaleMultiplier = timeScaleMultiplier;
    }

    public MissionRun getMissionRun() {
        return missionRun;
    }

    public void setMissionRun(MissionRun missionRun) {
        this.missionRun = missionRun;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}