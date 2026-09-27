package com.astra.dto;

import com.astra.model.GroundStation;

import java.time.Instant;

public class CommunicationSimulationModels {

    public record ContactWindow(
        Long satelliteId, 
        Long groundStationId, 
        Instant startTime, 
        Instant endTime
        ) {}

    public record ActiveCommunication(
        Long satelliteId, 
        Long groundStationId, 
        double elevationDeg, 
        double distanceKm
        ) {}

    public record LinkBudgetDto(
            double frequencyHz,
            double txPowerDbm,
            double txGainDbi,
            double rxGainDbi,
            double miscLossesDb,
            double bandwidthHz,
            double systemTempK,
            int packetSizeBytes,
            double minElevationDeg
    ) {
        // Standard S-band downlink
        public static LinkBudgetDto defaultSband() {
            return new LinkBudgetDto(
                    2.4e9,   // 2.4 GHz
                    30.0,    // 1W Tx
                    3.0,     // 3 dBi satellite omni antenna
                    15.0,    // 15 dBi ground station dish antenna
                    2.0,     // 2 dB loss for atmosphere, cables, etc.
                    1.0e6,   // 1 MHz bandwidth
                    290.0,   // 290 K noise temp
                    1024,    // 1 KB packets (8192 bits)
                    5.0      // 5 deg elevation mask
            );
        }
    }

    public record CommunicationSimulationRequest(
            String tleLine1,
            String tleLine2,
            GroundStation groundStation,
            LinkBudgetDto linkBudget,
            int durationSeconds,
            int stepSeconds
    ) {}

    public record TelemetryPoint(
            Instant timestamp,
            long elapsedSeconds,
            double elevationDeg,
            double azimuthDeg,
            double rangeKm,
            double rssiDbm,
            double snrDb,
            double psrPercentage,
            boolean isVisible,
            double temperature // equilibrium temperature in degrees Celsius
    ) {}
}
