package com.astra.service;

import com.astra.model.Satellite;
import com.astra.model.SimulationSession;
import com.astra.model.PowerSource;
import com.astra.repository.SatelliteRepository;
import com.astra.service.scenario.ScenarioEngine;
import org.springframework.context.ApplicationEventPublisher;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SatelliteCommandServiceTest {
    private final SatelliteRepository repository = mock(SatelliteRepository.class);
    private final ScenarioEngine scenarioEngine = mock(ScenarioEngine.class);
    private final OrbitalSimulationService orbit = mock(OrbitalSimulationService.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final UUID sessionId = UUID.randomUUID();
    private final SimulationSession session = mock(SimulationSession.class);
    private final SatelliteCommandService service =
            new SatelliteCommandService(repository, scenarioEngine, orbit, eventPublisher);

    @Test
    void commandsPersistRequestedValuesAndPreserveIdentity() {
        Satellite satellite = new Satellite();
        satellite.setId(7L);
        satellite.setName("ASTRA");
        satellite.setMass(100.0);
        satellite.setPayloadMass(10.0);
        satellite.setSimulationSession(session);
        when(session.getId()).thenReturn(sessionId);
        when(repository.findById(7L)).thenReturn(Optional.of(satellite));
        when(repository.save(satellite)).thenReturn(satellite);
        assertSame(satellite, service.changeAltitude(sessionId, 7L, 400_000.0).orElseThrow());
        service.changeSpeed(sessionId, 7L, 7700.0);
        service.changePosition(sessionId, 7L, -30.0, 120.0);
        service.changeBatteryLevel(sessionId, 7L, 75.0);
        service.changeTemperature(sessionId, 7L, -20.0);
        doAnswer(invocation -> {
            satellite.setPayloadDeployed(true);
            satellite.setMass(90.0);
            return null;
        }).when(orbit).releasePayload(satellite);
        service.deployPayload(sessionId, 7L);
        assertAll(
                () -> assertEquals(400_000.0, satellite.getAltitude()),
                () -> assertEquals(7700.0, satellite.getVelocity()),
                () -> assertEquals(-30.0, satellite.getLatitude()),
                () -> assertEquals(120.0, satellite.getLongitude()),
                () -> assertEquals(75.0, satellite.getBatteryLevel()),
                () -> assertEquals(-20.0, satellite.getTemperature()),
                () -> assertTrue(satellite.getPayloadDeployed()),
                () -> assertEquals(90.0, satellite.getMass()),
                () -> assertEquals("ASTRA", satellite.getName()),
                () -> assertEquals(7L, satellite.getId()));
        verify(repository, times(6)).save(satellite);
    }

    @Test
    void panelsCanBeDeployedAndRetracted() {
        Satellite satellite = new Satellite();
        satellite.setSimulationSession(session);
        when(repository.findById(7L)).thenReturn(Optional.of(satellite));
        when(repository.save(satellite)).thenReturn(satellite);
        when(session.getId()).thenReturn(sessionId);
        service.toggleSolarPanels(sessionId, 7L);
        assertTrue(satellite.getSolarPanelsDeployed());
        verify(orbit).reconfigureSolarPanels(satellite);
        service.toggleSolarPanels(sessionId, 7L);
        assertFalse(satellite.getSolarPanelsDeployed());
        verify(repository, times(2)).save(satellite);
    }

    @Test
    void powerCommandTogglesBetweenBatteryAndFuelAndSkipsAnEmptySource() {
        Satellite satellite = new Satellite();
        satellite.setBatteryLevel(80.0);
        satellite.setFuelLevel(60.0);
        satellite.setSimulationSession(session);
        when(repository.findById(7L)).thenReturn(Optional.of(satellite));
        when(repository.save(satellite)).thenReturn(satellite);
        when(session.getId()).thenReturn(sessionId);

        assertEquals(PowerSource.FUEL, service.togglePowerSource(sessionId, 7L).orElseThrow().getActivePowerSource());
        assertEquals(PowerSource.BATTERY, service.togglePowerSource(sessionId, 7L).orElseThrow().getActivePowerSource());

        satellite.setFuelLevel(0.0);
        assertEquals(PowerSource.BATTERY, service.togglePowerSource(sessionId, 7L).orElseThrow().getActivePowerSource());
    }

    @Test
    void depletedBatteryAutomaticallySelectsFuel() {
        Satellite satellite = new Satellite();
        satellite.setBatteryLevel(0.0);
        satellite.setFuelLevel(40.0);
        satellite.setSimulationSession(session);
        when(repository.findById(7L)).thenReturn(Optional.of(satellite));
        when(repository.save(satellite)).thenReturn(satellite);
        when(session.getId()).thenReturn(sessionId);

        assertEquals(PowerSource.FUEL, service.togglePowerSource(sessionId, 7L).orElseThrow().getActivePowerSource());
    }

    @Test
    void alreadyReleasedPayloadIsNotSeparatedTwice() {
        Satellite satellite = new Satellite();
        satellite.setPayloadDeployed(true);
        satellite.setSimulationSession(session);
        when(repository.findById(7L)).thenReturn(Optional.of(satellite));
        when(session.getId()).thenReturn(sessionId);

        assertSame(satellite, service.deployPayload(sessionId, 7L).orElseThrow());

        verify(repository, never()).save(any());
        verifyNoInteractions(orbit, scenarioEngine);
    }

    @Test
    void missingSatelliteDoesNotWriteAnything() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertTrue(service.changeAltitude(sessionId, 99L, 1.0).isEmpty());
        assertTrue(service.changeSpeed(sessionId, 99L, 1.0).isEmpty());
        assertTrue(service.changePosition(sessionId, 99L, 1.0, 2.0).isEmpty());
        assertTrue(service.changeBatteryLevel(sessionId, 99L, 1.0).isEmpty());
        assertTrue(service.changeTemperature(sessionId, 99L, 1.0).isEmpty());
        assertTrue(service.deployPayload(sessionId, 99L).isEmpty());
        assertTrue(service.toggleSolarPanels(sessionId, 99L).isEmpty());
        assertTrue(service.togglePowerSource(sessionId, 99L).isEmpty());
        verify(repository, never()).save(any());
    }

}
