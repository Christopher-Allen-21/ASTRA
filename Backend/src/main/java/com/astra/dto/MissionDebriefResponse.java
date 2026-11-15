package com.astra.dto;

import java.util.UUID;

public record MissionDebriefResponse(
    UUID sessionId,
    Long missionRunId,
    String status,
    double elapsedSeconds,
    int completedObjectives,
    int failedObjectives,
    double score,
    Long scenarioId
) {}