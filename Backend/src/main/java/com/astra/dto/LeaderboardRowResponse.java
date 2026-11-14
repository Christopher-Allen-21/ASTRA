package com.astra.dto;

public record LeaderboardRowResponse(
    String username,
    double totalScore,
    long completedMissions,
    long failedMissions,
    Double bestSuccessfulCompletionTime
) {}