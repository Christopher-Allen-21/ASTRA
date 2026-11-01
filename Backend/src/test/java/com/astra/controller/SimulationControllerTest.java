package com.astra.controller;

import com.astra.service.scenario.ScenarioEngine;
import com.astra.service.*;
import com.astra.model.SimulationSession;
import com.astra.repository.SimulationSessionRepository;
import com.astra.repository.SatelliteRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.UUID;
import java.util.List;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SimulationControllerTest {
    @Test
    void speedCommandValidatesAndReadsBackSharedState() throws Exception {
        var sessionId = UUID.randomUUID();
        var session = mock(SimulationSession.class);
        when(session.getId()).thenReturn(sessionId);
        var authService = mock(AuthService.class);
        when(authService.getActiveSimulationSessionForUser("test-user")).thenReturn(session);
        var authentication = new UsernamePasswordAuthenticationToken("test-user", "password", List.of());
        SecurityContextHolder.getContext().setAuthentication(authentication);
        var scheduler = new SimulationScheduler(mock(SatelliteRepository.class), mock(SimulationSessionRepository.class),
                mock(OrbitalSimulationService.class), mock(GroundStationService.class), mock(PassPredictionService.class),
                mock(TelemetryWebSocketHandler.class), mock(ScenarioEngine.class));
        var mvc = MockMvcBuilders.standaloneSetup(new SimulationController(scheduler, authService)).build();
        
        mvc.perform(get("/api/simulation/speed").principal(authentication)).andExpect(status().isOk()).andExpect(jsonPath("$.speedMultiplier").value(1));
        
        for (int speed : new int[]{2, 10, 1}) {
            mvc.perform(put("/api/simulation/speed").principal(authentication).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"speedMultiplier\":" + speed + "}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.speedMultiplier").value(speed));
        }
        
        for (String invalid : new String[]{"0", "-1", "3", "null"}) {
            mvc.perform(put("/api/simulation/speed").principal(authentication).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"speedMultiplier\":" + invalid + "}"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/simulation/speed").principal(authentication)).andExpect(jsonPath("$.speedMultiplier").value(1));
    }
}
