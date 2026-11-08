package com.astra.controller;

import com.astra.model.Satellite;
import com.astra.model.SimulationSession;
import com.astra.service.AuthService;
import com.astra.service.OrbitalSimulationService;
import com.astra.service.PassPredictionService;
import com.astra.service.SatelliteCommandService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SatelliteCommandControllerTest {
    private final SatelliteCommandService service = mock(SatelliteCommandService.class);
    private final PassPredictionService predictions = mock(PassPredictionService.class);
    private final OrbitalSimulationService orbit = mock(OrbitalSimulationService.class);
    private final AuthService authService = mock(AuthService.class);
    private final SimulationSession session = mock(SimulationSession.class);
    private final UUID sessionId = UUID.randomUUID();
    private final UsernamePasswordAuthenticationToken authentication =
            new UsernamePasswordAuthenticationToken("test-user", "password", List.of());

    private org.springframework.test.web.servlet.MockMvc mvc() {
        when(session.getId()).thenReturn(sessionId);
        when(authService.getActiveSimulationSessionForUser("test-user")).thenReturn(session);
        SecurityContextHolder.getContext().setAuthentication(authentication);
        return MockMvcBuilders.standaloneSetup(
                new SatelliteCommandController(service, predictions, orbit, authService)).build();
    }

    @Test
    void temperatureCommandReturnsUpdatedSatellite() throws Exception {
        Satellite satellite = new Satellite(); satellite.setId(1L); satellite.setTemperature(-25.0);
        when(service.changeTemperature(sessionId, 1L, -25.0)).thenReturn(Optional.of(satellite));
        mvc().perform(put("/api/satellites/1/commands/temperature").principal(authentication).param("temperature", "-25"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.temperature").value(-25.0));
        verify(service).changeTemperature(sessionId, 1L, -25.0);
    }

    @Test
    void missingSatelliteReturns404() throws Exception {
        when(service.deployPayload(sessionId, 99L)).thenReturn(Optional.empty());
        when(predictions.isSatelliteVisible(99L, 2L, null)).thenReturn(true);
        mvc().perform(put("/api/satellites/99/commands/deploy-payload").principal(authentication).param("groundStationId", "2"))
                .andExpect(status().isNotFound());
    }

    @Test
    void divertPowerRequiresContactAndReturnsUpdatedSatellite() throws Exception {
        Satellite satellite = new Satellite();
        satellite.setId(1L);
        satellite.setFuelLevel(75.0);
        satellite.setActivePowerSource(com.astra.model.PowerSource.FUEL);
        when(predictions.isSatelliteVisible(1L, 2L, null)).thenReturn(true);
        when(service.togglePowerSource(sessionId, 1L)).thenReturn(Optional.of(satellite));

        mvc().perform(put("/api/satellites/1/commands/divert-power").principal(authentication)
                        .param("groundStationId", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activePowerSource").value("FUEL"))
                .andExpect(jsonPath("$.fuelLevel").value(75.0));

        verify(service).togglePowerSource(sessionId, 1L);
    }

    @Test
    void missingOrMalformedTemperatureReturns400WithoutCallingService() throws Exception {
        var mvc = mvc();
        mvc.perform(put("/api/satellites/1/commands/temperature").principal(authentication)).andExpect(status().isBadRequest());
        mvc.perform(put("/api/satellites/1/commands/temperature").principal(authentication).param("temperature", "hot"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
