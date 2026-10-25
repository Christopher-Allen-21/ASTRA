package com.astra.controller;

import com.astra.service.scenario.ScenarioEngine;
import com.astra.service.*;
import com.astra.repository.SatelliteRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SimulationControllerTest {
    @Test
    void speedCommandValidatesAndReadsBackSharedState() throws Exception {
        var scheduler = new SimulationScheduler(mock(SatelliteRepository.class), mock(OrbitalSimulationService.class),
                mock(GroundStationService.class), mock(PassPredictionService.class), mock(TelemetryWebSocketHandler.class), mock(ScenarioEngine.class));
        var mvc = MockMvcBuilders.standaloneSetup(new SimulationController(scheduler)).build();
        
        mvc.perform(get("/api/simulation/speed")).andExpect(status().isOk()).andExpect(jsonPath("$.speedMultiplier").value(1));
        
        for (int speed : new int[]{2, 10, 1}) {
            mvc.perform(put("/api/simulation/speed").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"speedMultiplier\":" + speed + "}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.speedMultiplier").value(speed));
        }
        
        for (String invalid : new String[]{"0", "-1", "3", "null"}) {
            mvc.perform(put("/api/simulation/speed").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"speedMultiplier\":" + invalid + "}"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/simulation/speed")).andExpect(jsonPath("$.speedMultiplier").value(1));
    }
}
