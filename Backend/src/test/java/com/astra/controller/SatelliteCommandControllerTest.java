package com.astra.controller;

import com.astra.model.Satellite;
import com.astra.service.OrbitalSimulationService;
import com.astra.service.PassPredictionService;
import com.astra.service.SatelliteCommandService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SatelliteCommandControllerTest {
    private final SatelliteCommandService service = mock(SatelliteCommandService.class);
    private final PassPredictionService predictions = mock(PassPredictionService.class);
    private final OrbitalSimulationService orbit = mock(OrbitalSimulationService.class);

    @Test
    void temperatureCommandReturnsUpdatedSatellite() throws Exception {
        Satellite satellite = new Satellite(); satellite.setId(1L); satellite.setTemperature(-25.0);
        when(service.changeTemperature(1L, -25.0)).thenReturn(Optional.of(satellite));
        MockMvcBuilders.standaloneSetup(new SatelliteCommandController(service, predictions, orbit)).build()
                .perform(put("/api/satellites/1/commands/temperature").param("temperature", "-25"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.temperature").value(-25.0));
        verify(service).changeTemperature(1L, -25.0);
    }

    @Test
    void missingSatelliteReturns404() throws Exception {
        when(service.deployPayload(99L)).thenReturn(Optional.empty());
        when(predictions.isSatelliteVisible(99L, 2L, null)).thenReturn(true);
        MockMvcBuilders.standaloneSetup(new SatelliteCommandController(service, predictions, orbit)).build()
            .perform(put("/api/satellites/99/commands/deploy-payload").param("groundStationId", "2"))
                .andExpect(status().isNotFound());
    }

    @Test
    void missingOrMalformedTemperatureReturns400WithoutCallingService() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new SatelliteCommandController(service, predictions, orbit)).build();
        mvc.perform(put("/api/satellites/1/commands/temperature")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/satellites/1/commands/temperature").param("temperature", "hot"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
