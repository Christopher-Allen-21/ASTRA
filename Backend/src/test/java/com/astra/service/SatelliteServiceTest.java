package com.astra.service;

import com.astra.model.Satellite;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.SatelliteRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SatelliteServiceTest {
    private final SatelliteRepository repository = mock(SatelliteRepository.class);
    private final ContactWindowRepository contactWindows = mock(ContactWindowRepository.class);
    private final OrbitalSimulationService orbit = mock(OrbitalSimulationService.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final SatelliteService service = new SatelliteService(repository, contactWindows, orbit, eventPublisher);

    @Test
    void creationInitializesOrbitAfterSavingAndReturnsTemperature() {
        Satellite satellite = new Satellite();
        when(repository.save(satellite)).thenAnswer(call -> { satellite.setId(1L); return satellite; });
        doAnswer(call -> { assertEquals(1L, satellite.getId()); satellite.setTemperature(22.0); return null; })
                .when(orbit).initializeSatellite(satellite);
        assertEquals(22.0, service.createSatellite(satellite).getTemperature());
        var order = inOrder(repository, orbit);
        order.verify(repository).save(satellite);
        order.verify(orbit).initializeSatellite(satellite);
        order.verify(repository).save(satellite);
        verify(eventPublisher).publishEvent(any(PassPredictionRefreshRequested.class));
    }

    @Test
    void updatePreservesSimulationAndDeploymentState() {
        Satellite existing = new Satellite();
        existing.setId(1L);
        existing.setTemperature(-10.0);
        existing.setPayloadDeployed(true);
        Satellite changes = new Satellite();
        changes.setName("Updated");
        changes.setMass(120.0);
        changes.setAltitude(500_000.0);
        changes.setVelocity(7500.0);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);
        assertSame(existing, service.updateSatellite(1L, changes).orElseThrow());
        assertAll(
                () -> assertEquals("Updated", existing.getName()),
                () -> assertEquals(120.0, existing.getMass()),
                () -> assertEquals(500_000.0, existing.getAltitude()),
                () -> assertEquals(7500.0, existing.getVelocity()),
                () -> assertEquals(-10.0, existing.getTemperature()),
                () -> assertTrue(existing.getPayloadDeployed()));
    }

    @Test
    void missingUpdateAndDeleteDoNotWrite() {
        when(repository.findById(1L)).thenReturn(Optional.empty());
        assertTrue(service.updateSatellite(1L, new Satellite()).isEmpty());
        assertFalse(service.deleteSatellite(1L));
        verify(repository, never()).save(any());
        verify(repository, never()).deleteById(any());
        verifyNoInteractions(contactWindows, orbit, eventPublisher);
    }

    @Test
    void existingSatelliteCanBeDeleted() {
        when(repository.existsById(1L)).thenReturn(true);
        assertTrue(service.deleteSatellite(1L));
        var order = inOrder(contactWindows, repository, orbit, eventPublisher);
        order.verify(contactWindows).deleteBySatelliteId(1L);
        order.verify(repository).deleteById(1L);
        order.verify(orbit).removeSatellite(1L);
        order.verify(eventPublisher).publishEvent(any(PassPredictionRefreshRequested.class));
    }
}
