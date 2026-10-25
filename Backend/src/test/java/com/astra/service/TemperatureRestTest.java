package com.astra.service;

import com.astra.config.OrekitConfig;
import com.astra.controller.SatelliteController;
import com.astra.model.Satellite;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.GroundStationRepository;
import com.astra.repository.SatelliteRepository;
import com.astra.repository.ScenarioRepository;
import com.astra.service.scenario.ScenarioEngine;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TemperatureRestTest {
    @BeforeAll
    static void loadOrekit() {
        new OrekitConfig().initializeOrekit();
    }

    @Test
    void propagatedTemperatureIsSavedAndReturnedBySatelliteEndpoints() throws Exception {
        Satellite satellite = new Satellite();
        satellite.setId(1L);
        satellite.setSemiMajorAxis(6_771_000.0);
        satellite.setEccentricity(0.001);
        satellite.setInclination(51.6);
        satellite.setArgumentOfPerigee(0.0);
        satellite.setRaan(0.0);
        satellite.setMeanAnomaly(0.0);
        SatelliteRepository repository = mock(SatelliteRepository.class);
        when(repository.findById(1L)).thenReturn(Optional.of(satellite));
        when(repository.findAll()).thenReturn(List.of(satellite));
        var simulation = new OrbitalSimulationService(repository);
        simulation.initializeSatellite(satellite);
        assertNotNull(satellite.getTemperature());
        satellite.setTemperature(null);
        simulation.propagateSatellite(1L, 60);
        assertTrue(Double.isFinite(satellite.getTemperature()));
        verify(repository, times(2)).save(satellite);

        var mvc = MockMvcBuilders.standaloneSetup(
            new SatelliteController(new SatelliteService(repository, mock(ContactWindowRepository.class), simulation,
                mock(ApplicationEventPublisher.class), mock(GroundStationRepository.class),
                mock(ScenarioRepository.class), mock(ScenarioEngine.class)))).build();
        mvc.perform(get("/api/satellites/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.temperature").value(satellite.getTemperature()));
        mvc.perform(get("/api/satellites"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].temperature").value(satellite.getTemperature()));
    }

}
