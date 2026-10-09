package com.astra.service;

import com.astra.controller.SatelliteCommandController;
import com.astra.model.ContactWindow;
import com.astra.model.Satellite;
import com.astra.repository.ContactWindowRepository;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SimulationContactTimeTest {
    @Test
    void statusAndCommandsUseSimulatedTimeInsteadOfWallClock() {
        var simulatedTime = Instant.parse("2030-01-01T12:00:00Z");
        var orbit = mock(OrbitalSimulationService.class);
        when(orbit.getSimulationInstant(7L)).thenReturn(simulatedTime);
        
        var repository = mock(ContactWindowRepository.class);
        var window = ContactWindow.builder().aosTime(simulatedTime.minusSeconds(60))
                .losTime(simulatedTime.plusSeconds(60)).build();
        when(repository.findCurrentContactWindow(7L, 2L, simulatedTime)).thenReturn(Optional.of(window));
        
        var predictions = new PassPredictionService(repository, orbit);
        var status = predictions.getContactStatus(7L, 2L);
        assertTrue(status.isCurrentlyVisible());
        assertEquals(simulatedTime, status.getSimulationTime());
        
        var commands = mock(SatelliteCommandService.class);
        when(commands.deployPayload(7L)).thenReturn(Optional.of(new Satellite()));
        
        var controller = new SatelliteCommandController(commands, predictions, orbit);
        assertEquals(200, controller.deployPayload(7L, 2L).getStatusCode().value());
        verify(commands).deployPayload(7L);
        verify(repository, times(2)).findCurrentContactWindow(7L, 2L, simulatedTime);
    }
}
