package com.astra.service;

import com.astra.service.scenario.ScenarioEngine;
import com.astra.dto.OrbitalTelemetry;
import com.astra.model.Satellite;
import com.astra.repository.SatelliteRepository;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.mockito.Mockito.*;

class SimulationSchedulerTest {
    @Test
    void failedSatelliteDoesNotPreventOthersFromUpdatingAndPublishing() {
        var repository = mock(SatelliteRepository.class);
        var orbit = mock(OrbitalSimulationService.class);
        var stations = mock(GroundStationService.class);
        var predictions = mock(PassPredictionService.class);
        var telemetry = mock(TelemetryWebSocketHandler.class);
        
        Satellite failed = new Satellite(); failed.setId(1L);
        Satellite next = new Satellite(); next.setId(2L);
        Satellite updated = new Satellite(); updated.setId(2L); updated.setLatitude(42.0);
        
        when(repository.findAll()).thenReturn(List.of(failed, next));
        when(orbit.propagateSatellite(1L, 1.0)).thenThrow(new IllegalArgumentException("Invalid orbit"));
        when(orbit.propagateSatellite(2L, 1.0)).thenReturn(updated);
        
        new SimulationScheduler(repository, orbit, stations, predictions, telemetry, mock(ScenarioEngine.class)).updateSatellites();
        
        verify(orbit).propagateSatellite(2L, 1.0);
        verify(telemetry).publish(List.of(OrbitalTelemetry.from(updated)), 1);
        verifyNoInteractions(stations, predictions);
    }

    @Test
    void changingSpeedAdvancesWholeFleetAndCanReturnToNormal() {
        var repository = mock(SatelliteRepository.class);
        var orbit = mock(OrbitalSimulationService.class);
        var telemetry = mock(TelemetryWebSocketHandler.class);
        var first = new Satellite(); first.setId(1L);
        var second = new Satellite(); second.setId(2L);
        
        when(repository.findAll()).thenReturn(List.of(first, second));
        when(orbit.propagateSatellite(eq(1L), anyDouble())).thenReturn(first);
        when(orbit.propagateSatellite(eq(2L), anyDouble())).thenReturn(second);
        
        var scheduler = new SimulationScheduler(repository, orbit, mock(GroundStationService.class),
                mock(PassPredictionService.class), telemetry, mock(ScenarioEngine.class));
        
        for (int speed : new int[]{2, 10, 1}) {
            org.junit.jupiter.api.Assertions.assertTrue(scheduler.setSpeedMultiplier(speed));
            scheduler.updateSatellites();
            verify(orbit).propagateSatellite(1L, speed);
            verify(orbit).propagateSatellite(2L, speed);
            verify(telemetry).publish(List.of(OrbitalTelemetry.from(first), OrbitalTelemetry.from(second)), speed);
        }

        org.junit.jupiter.api.Assertions.assertFalse(scheduler.setSpeedMultiplier(3));
        org.junit.jupiter.api.Assertions.assertEquals(1, scheduler.getSpeedMultiplier());
    }

    @Test
    void emptyFleetPublishesEmptyFrame() {
        var repository = mock(SatelliteRepository.class);
        var orbit = mock(OrbitalSimulationService.class);
        var stations = mock(GroundStationService.class);
        var predictions = mock(PassPredictionService.class);
        var telemetry = mock(TelemetryWebSocketHandler.class);
        
        when(repository.findAll()).thenReturn(List.of());
        
        new SimulationScheduler(repository, orbit, stations, predictions, telemetry, mock(ScenarioEngine.class)).updateSatellites();
        
        verifyNoInteractions(orbit, stations, predictions);
        verify(telemetry).publish(List.of(), 1);
    }

    @Test
    void dailyPredictionsContinueAfterInvalidSatelliteAndCoverAllStations() {
        new com.astra.config.OrekitConfig().initializeOrekit();
        var repository = mock(SatelliteRepository.class);
        var orbit = mock(OrbitalSimulationService.class);
        var stations = mock(GroundStationService.class);
        var predictions = mock(PassPredictionService.class);
        var telemetry = mock(TelemetryWebSocketHandler.class);
        var invalid = new Satellite(); invalid.setId(1L);
        var valid = new Satellite(); valid.setId(2L);
        valid.setSemiMajorAxis(6778137.0);
        valid.setEccentricity(0.001);
        valid.setInclination(51.6);
        valid.setArgumentOfPerigee(0.0);
        valid.setRaan(0.0);
        valid.setMeanAnomaly(0.0);
        var first = new com.astra.model.GroundStation();
        var second = new com.astra.model.GroundStation();
        
        when(repository.findAll()).thenReturn(List.of(invalid, valid));
        when(stations.getAllGroundStations()).thenReturn(List.of(first, second));
        
        new SimulationScheduler(repository, orbit, stations, predictions, telemetry, mock(ScenarioEngine.class)).generateDailyPassPredictions();
        
        verify(predictions).deleteAllWindows();
        verify(predictions).calculateAndSavePasses(any(org.orekit.propagation.Propagator.class), eq(valid), eq(first), eq(24));
        verify(predictions).calculateAndSavePasses(any(org.orekit.propagation.Propagator.class), eq(valid), eq(second), eq(24));
        verifyNoMoreInteractions(predictions);
        verifyNoInteractions(orbit, telemetry);
    }

    @Test
    void dailyPredictionsCleanPastWindowsWithoutPublishingTelemetry() {
        var repository = mock(SatelliteRepository.class);
        var orbit = mock(OrbitalSimulationService.class);
        var stations = mock(GroundStationService.class);
        var predictions = mock(PassPredictionService.class);
        var telemetry = mock(TelemetryWebSocketHandler.class);
        
        when(repository.findAll()).thenReturn(List.of());
        when(stations.getAllGroundStations()).thenReturn(List.of());
        
        new SimulationScheduler(repository, orbit, stations, predictions, telemetry, mock(ScenarioEngine.class)).generateDailyPassPredictions();
        
        verify(predictions).deleteAllWindows();
        verifyNoMoreInteractions(predictions);
        verifyNoInteractions(orbit, telemetry);
    }
}
