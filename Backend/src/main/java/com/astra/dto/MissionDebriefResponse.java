package com.astra.dto;

public record MissionDebriefResponse(
    Long sessionId,
    Long missionRunId,
    String status,
    double elapsedSeconds,
    int completedObjectives,
    int failedObjectives,
    double score
) {}