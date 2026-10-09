package com.astra.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class ContactStatusDTO {
    private Instant simulationTime;
    private Long satelliteId;
    private Long groundStationId;
    private boolean currentlyVisible;
    private Instant nextAos; // AOS (Acquisition of Signal)
    private Instant nextLos; // LOS (Loss of Signal)
}