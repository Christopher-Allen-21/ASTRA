package com.astra.service;

import com.astra.dto.OrbitalTelemetry;
import com.astra.model.GroundStation;
import com.astra.model.Satellite;
import com.astra.model.SimulationSession;
import com.astra.repository.SatelliteRepository;
import com.astra.repository.SimulationSessionRepository;
import com.astra.service.scenario.ScenarioEngine;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SimulationSchedulerTest {
    private static final UUID SESSION_ID = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");

    private static SimulationScheduler scheduler(
            SatelliteRepository satellites,
            OrbitalSimulationService orbit,
            GroundStationService stations,
            PassPredictionService predictions,
            TelemetryWebSocketHandler telemetry
    ) {
        return new SimulationScheduler(satellites, mock(SimulationSessionRepository.class), orbit,
                stations, predictions, telemetry, mock(ScenarioEngine.class));
    }

    private static SimulationSession session() {
        SimulationSession session = mock(SimulationSession.class);
        when(session.getId()).thenReturn(SESSION_ID);
        return session;
    }

    private static void updateSession(SimulationScheduler scheduler) throws Exception {
        Method update = SimulationScheduler.class.getDeclaredMethod("updateSatellitesForSession", UUID.class);
        update.setAccessible(true);
        update.invoke(scheduler, SESSION_ID);
    }

    @Test
    void failedSatelliteDoesNotPreventOthersFromUpdatingAndPublishing() throws Exception {
        var repository = mock(SatelliteRepository.class);
        var orbit = mock(OrbitalSimulationService.class);
        var stations = mock(GroundStationService.class);
        var predictions = mock(PassPredictionService.class);
        var telemetry = mock(TelemetryWebSocketHandler.class);
        var session = session();

        Satellite failed = new Satellite(); failed.setId(1L); failed.setSimulationSession(session);
        Satellite next = new Satellite(); next.setId(2L); next.setSimulationSession(session);
        Satellite updated = new Satellite(); updated.setId(2L); updated.setLatitude(42.0);

        when(repository.findBySimulationSession_Id(SESSION_ID)).thenReturn(List.of(failed, next));
        when(repository.existsById(1L)).thenReturn(true);
        when(orbit.propagateSatellite(1L, 1.0)).thenThrow(new IllegalArgumentException("Invalid orbit"));
        when(orbit.propagateSatellite(2L, 1.0)).thenReturn(updated);
        when(orbit.getOrbitPath(2L)).thenReturn(List.of());

        updateSession(scheduler(repository, orbit, stations, predictions, telemetry));

        verify(orbit).propagateSatellite(2L, 1.0);
        verify(telemetry).publishToSession(SESSION_ID, List.of(OrbitalTelemetry.from(updated)), 1);
        verifyNoInteractions(stations, predictions);
    }

    @Test
    void changingSpeedAdvancesWholeFleetAndCanReturnToNormal() throws Exception {
        var repository = mock(SatelliteRepository.class);
        var orbit = mock(OrbitalSimulationService.class);
        var telemetry = mock(TelemetryWebSocketHandler.class);
        var first = new Satellite(); first.setId(1L);
        var second = new Satellite(); second.setId(2L);

        when(repository.findBySimulationSession_Id(SESSION_ID)).thenReturn(List.of(first, second));
        when(orbit.propagateSatellite(eq(1L), anyDouble())).thenReturn(first);
        when(orbit.propagateSatellite(eq(2L), anyDouble())).thenReturn(second);
        when(orbit.getOrbitPath(anyLong())).thenReturn(List.of());

        var scheduler = scheduler(repository, orbit, mock(GroundStationService.class),
                mock(PassPredictionService.class), telemetry);

        for (int speed : new int[]{2, 10, 1}) {
            org.junit.jupiter.api.Assertions.assertTrue(scheduler.setSpeedMultiplier(SESSION_ID, speed));
            updateSession(scheduler);
            verify(orbit).propagateSatellite(1L, speed);
            verify(orbit).propagateSatellite(2L, speed);
            verify(telemetry).publishToSession(SESSION_ID,
                    List.of(OrbitalTelemetry.from(first), OrbitalTelemetry.from(second)), speed);
        }

        org.junit.jupiter.api.Assertions.assertFalse(scheduler.setSpeedMultiplier(SESSION_ID, 3));
        org.junit.jupiter.api.Assertions.assertEquals(1, scheduler.getSpeedMultiplier(SESSION_ID));
    }

    @Test
    void emptyFleetDoesNotPublishTelemetry() throws Exception {
        var repository = mock(SatelliteRepository.class);
        var orbit = mock(OrbitalSimulationService.class);
        var stations = mock(GroundStationService.class);
        var predictions = mock(PassPredictionService.class);
        var telemetry = mock(TelemetryWebSocketHandler.class);

        when(repository.findBySimulationSession_Id(SESSION_ID)).thenReturn(List.of());

        updateSession(scheduler(repository, orbit, stations, predictions, telemetry));

        verifyNoInteractions(orbit, stations, predictions, telemetry);
    }

    @Test
    void dailyPredictionsContinueAfterInvalidSatelliteAndCoverAllStations() {
        new com.astra.config.OrekitConfig().initializeOrekit();
        var repository = mock(SatelliteRepository.class);
        var orbit = mock(OrbitalSimulationService.class);
        var stations = mock(GroundStationService.class);
        var predictions = mock(PassPredictionService.class);
        var session = session();
        var invalid = new Satellite(); invalid.setId(1L); invalid.setSimulationSession(session);
        var valid = new Satellite(); valid.setId(2L); valid.setSimulationSession(session);
        valid.setSemiMajorAxis(6778137.0);
        valid.setEccentricity(0.001);
        valid.setInclination(51.6);
        valid.setArgumentOfPerigee(0.0);
        valid.setRaan(0.0);
        valid.setMeanAnomaly(0.0);
        GroundStation first = new GroundStation();
        GroundStation second = new GroundStation();

        when(repository.findBySimulationSession_Id(SESSION_ID)).thenReturn(List.of(invalid, valid));
        when(stations.getGroundStationsForSimulationSession(session)).thenReturn(List.of(first, second));
        when(orbit.createPropagator(any(Satellite.class))).thenAnswer(invocation -> {
            Satellite requested = invocation.getArgument(0);
            if (requested.getSemiMajorAxis() == null) {
                throw new IllegalArgumentException("Invalid orbital elements");
            }
            return mock(org.orekit.propagation.Propagator.class);
        });

        scheduler(repository, orbit, stations, predictions, mock(TelemetryWebSocketHandler.class))
                .generatePassPredictionsForSession(SESSION_ID);

        verify(predictions).deleteWindowsForSession(SESSION_ID);
        verify(predictions).calculateAndSavePasses(any(org.orekit.propagation.Propagator.class), eq(valid), eq(first), eq(24));
        verify(predictions).calculateAndSavePasses(any(org.orekit.propagation.Propagator.class), eq(valid), eq(second), eq(24));
        verifyNoMoreInteractions(predictions);
        verify(orbit, never()).propagateSatellite(anyLong(), anyDouble());
    }

    @Test
    void dailyPredictionsCleanPastWindowsWithoutPublishingTelemetry() {
        var repository = mock(SatelliteRepository.class);
        var orbit = mock(OrbitalSimulationService.class);
        var stations = mock(GroundStationService.class);
        var predictions = mock(PassPredictionService.class);

        when(repository.findBySimulationSession_Id(SESSION_ID)).thenReturn(List.of());

        scheduler(repository, orbit, stations, predictions, mock(TelemetryWebSocketHandler.class))
                .generatePassPredictionsForSession(SESSION_ID);

        verify(predictions).deleteWindowsForSession(SESSION_ID);
        verifyNoMoreInteractions(predictions);
        verifyNoInteractions(orbit, stations);
    }

    @Test
    void predictionsStartFromSatellitesCurrentSimulatedOrbit() {
        new com.astra.config.OrekitConfig().initializeOrekit();
        var repository = mock(SatelliteRepository.class);
        var orbit = mock(OrbitalSimulationService.class);
        var stations = mock(GroundStationService.class);
        var predictions = mock(PassPredictionService.class);
        var session = session();
        var satellite = new Satellite(); satellite.setId(2L); satellite.setSimulationSession(session);
        var station = new GroundStation();

        var launchDate = new org.orekit.time.AbsoluteDate(java.time.Instant.parse("2026-10-25T12:00:00Z").toString(),
                org.orekit.time.TimeScalesFactory.getUTC());
        var launchOrbit = new org.orekit.orbits.KeplerianOrbit(6_878_137.0, 0.0, Math.toRadians(28.4), 0.0, 0.0, 0.0,
                org.orekit.orbits.PositionAngleType.MEAN, org.orekit.frames.FramesFactory.getEME2000(), launchDate,
                org.orekit.utils.Constants.WGS84_EARTH_MU);
        var simulationDate = launchDate.shiftedBy(3_600.0);

        when(repository.findBySimulationSession_Id(SESSION_ID)).thenReturn(List.of(satellite));
        when(stations.getGroundStationsForSimulationSession(session)).thenReturn(List.of(station));
        when(orbit.getPropagator(2L)).thenReturn(new org.orekit.propagation.analytical.KeplerianPropagator(launchOrbit));
        when(orbit.getCurrentSimulationDate(2L)).thenReturn(simulationDate);
        when(orbit.createPropagator(eq(satellite), any(org.orekit.propagation.SpacecraftState.class)))
                .thenAnswer(invocation -> new org.orekit.propagation.analytical.KeplerianPropagator(
                        ((org.orekit.propagation.SpacecraftState) invocation.getArgument(1)).getOrbit()));

        scheduler(repository, orbit, stations, predictions, mock(TelemetryWebSocketHandler.class))
                .generatePassPredictionsForSession(SESSION_ID);

        var propagator = org.mockito.ArgumentCaptor.forClass(org.orekit.propagation.Propagator.class);
        verify(predictions).calculateAndSavePasses(propagator.capture(), eq(satellite), eq(station), eq(24));
        org.junit.jupiter.api.Assertions.assertEquals(simulationDate, propagator.getValue().getInitialState().getDate());
        org.junit.jupiter.api.Assertions.assertEquals(0.0, org.hipparchus.geometry.euclidean.threed.Vector3D.distance(
                launchOrbit.shiftedBy(3_600.0).getPosition(), propagator.getValue().getInitialState().getPosition()), 1e-3);
    }
}
