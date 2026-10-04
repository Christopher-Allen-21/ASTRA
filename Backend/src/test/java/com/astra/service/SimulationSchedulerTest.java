package com.astra.service;

import com.astra.model.GroundStation;
import com.astra.model.Satellite;
import com.astra.repository.SatelliteRepository;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.mockito.Mockito.*;

class SimulationSchedulerTest {
    @Test
    void failedSatelliteDoesNotPreventOthersFromUpdating() {
        var repository = mock(SatelliteRepository.class);
        var orbit = mock(OrbitalSimulationService.class);
        var stations = mock(GroundStationService.class);
        var contacts = mock(GroundStationContactService.class);
        var telemetry = mock(TelemetryWebSocketHandler.class);
        Satellite failed = new Satellite(); failed.setId(1L);
        Satellite next = new Satellite(); next.setId(2L);
        Satellite updated = new Satellite(); updated.setId(2L);
        GroundStation a = new GroundStation();
        GroundStation b = new GroundStation();
        when(repository.findAll()).thenReturn(List.of(failed, next));
        when(stations.getAllGroundStations()).thenReturn(List.of(a, b));
        when(orbit.propagateSatellite(1L, 1.0)).thenThrow(new IllegalArgumentException("Invalid orbit"));
        when(orbit.propagateSatellite(2L, 1.0)).thenReturn(updated);
        new SimulationScheduler(repository, orbit, stations, contacts, telemetry).updateSatellites();
        verify(contacts).evaluateContact(a, updated, 5.0);
        verify(contacts).evaluateContact(b, updated, 5.0);
        verifyNoMoreInteractions(contacts);
        verify(telemetry).publish(List.of(com.astra.dto.OrbitalTelemetry.from(updated)));
    }

    @Test
    void emptyFleetDoesNotPropagateOrEvaluateContacts() {
        var repository = mock(SatelliteRepository.class);
        var orbit = mock(OrbitalSimulationService.class);
        var stations = mock(GroundStationService.class);
        var contacts = mock(GroundStationContactService.class);
        var telemetry = mock(TelemetryWebSocketHandler.class);
        when(repository.findAll()).thenReturn(List.of());
        new SimulationScheduler(repository, orbit, stations, contacts, telemetry).updateSatellites();
        verifyNoInteractions(orbit, contacts);
        verify(telemetry).publish(List.of());
    }
}
