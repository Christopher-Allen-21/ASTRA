package com.astra.service;

import com.astra.controller.SatelliteCommandController;
import com.astra.model.ContactWindow;
import com.astra.model.Satellite;
import com.astra.model.SimulationSession;
import com.astra.repository.ContactWindowRepository;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import java.util.UUID;
import java.util.List;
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
        
        var predictions = spy(new PassPredictionService(repository, orbit));
        var status = predictions.getContactStatus(7L, 2L);
        assertTrue(status.isCurrentlyVisible());
        assertEquals(simulatedTime, status.getSimulationTime());
        
        var sessionId = UUID.randomUUID();
        var session = mock(SimulationSession.class);
        when(session.getId()).thenReturn(sessionId);
        var authService = mock(AuthService.class);
        when(authService.getActiveSimulationSessionForUser("test-user")).thenReturn(session);
        var authentication = new UsernamePasswordAuthenticationToken("test-user", "password", List.of());
        var commands = mock(SatelliteCommandService.class);
        when(commands.deployPayload(sessionId, 7L)).thenReturn(Optional.of(new Satellite()));
        doReturn(true).when(predictions).isSatelliteVisible(7L, 2L, simulatedTime);

        var controller = new SatelliteCommandController(commands, predictions, orbit, authService);
        assertEquals(200, controller.deployPayload(authentication, 7L, 2L).getStatusCode().value());
        verify(commands).deployPayload(sessionId, 7L);
        verify(predictions).isSatelliteVisible(7L, 2L, simulatedTime);
        verify(repository).findCurrentContactWindow(7L, 2L, simulatedTime);
    }
}
