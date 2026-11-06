package com.astra.dto;

public record SimulationSessionResponse(
        String id,
        String mode,
        String status,
        int speedMultiplier,
        boolean paused
) {
}
