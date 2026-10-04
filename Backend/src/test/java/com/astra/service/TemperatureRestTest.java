// package com.astra.service;

// import com.astra.config.OrekitConfig;
// import com.astra.controller.SatelliteController;
// import com.astra.dto.CommunicationSimulationModels.CommunicationSimulationRequest;
// import com.astra.model.GroundStation;
// import com.astra.model.Satellite;
// import com.astra.repository.SatelliteRepository;
// import org.junit.jupiter.api.BeforeAll;
// import org.junit.jupiter.api.Test;
// import org.springframework.test.web.servlet.setup.MockMvcBuilders;
// import tools.jackson.databind.json.JsonMapper;

// import java.util.List;
// import java.util.Optional;

// import static org.junit.jupiter.api.Assertions.*;
// import static org.mockito.Mockito.*;
// import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
// import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// class TemperatureRestTest {
//     @BeforeAll
//     static void loadOrekit() {
//         new OrekitConfig().initializeOrekit();
//     }

//     @Test
//     void propagatedTemperatureIsSavedAndReturnedBySatelliteEndpoints() throws Exception {
//         Satellite satellite = new Satellite();
//         satellite.setId(1L);
//         satellite.setSemiMajorAxis(6_771_000.0);
//         satellite.setEccentricity(0.001);
//         satellite.setInclination(51.6);
//         satellite.setArgumentOfPerigee(0.0);
//         satellite.setRaan(0.0);
//         satellite.setMeanAnomaly(0.0);
//         SatelliteRepository repository = mock(SatelliteRepository.class);
//         when(repository.findById(1L)).thenReturn(Optional.of(satellite));
//         when(repository.findAll()).thenReturn(List.of(satellite));
//         var simulation = new OrbitalSimulationService(repository);
//         simulation.initializeSatellite(satellite);
//         assertNotNull(satellite.getTemperature());
//         satellite.setTemperature(null);
//         simulation.propagateSatellite(1L, 60);
//         assertTrue(Double.isFinite(satellite.getTemperature()));
//         verify(repository, times(2)).save(satellite);

//         var mvc = MockMvcBuilders.standaloneSetup(new SatelliteController(
//                 new SatelliteService(repository, simulation), mock(CommunicationSimulationService.class))).build();
//         mvc.perform(get("/api/satellites/1"))
//                 .andExpect(status().isOk())
//                 .andExpect(jsonPath("$.temperature").value(satellite.getTemperature()));
//         mvc.perform(get("/api/satellites"))
//                 .andExpect(status().isOk())
//                 .andExpect(jsonPath("$[0].temperature").value(satellite.getTemperature()));
//     }

//     @Test
//     void simulationEndpointReturnsTemperatureAtEveryTimeStep() throws Exception {
//         var communication = new CommunicationSimulationService();
//         communication.init();
//         GroundStation station = new GroundStation();
//         station.setLatitude(40.0);
//         station.setLongitude(-75.0);
//         station.setAltitude(0.0);
//         var request = new CommunicationSimulationRequest(
//                 "1 25544U 98067A   21275.51834491  .00001264  00000-0  29621-4 0  9993",
//                 "2 25544  51.6442 208.9163 0004208  46.1234  78.5678 15.48815329302745",
//                 station, null, 120, 60);
//         var mvc = MockMvcBuilders.standaloneSetup(new SatelliteController(
//                 mock(SatelliteService.class), communication)).build();
//         mvc.perform(post("/api/satellites/simulate")
//                         .contentType("application/json")
//                         .content(JsonMapper.builder().build().writeValueAsString(request)))
//                 .andExpect(status().isOk())
//                 .andExpect(jsonPath("$.length()").value(3))
//                 .andExpect(jsonPath("$[0].temperature").isNumber())
//                 .andExpect(jsonPath("$[1].temperature").isNumber())
//                 .andExpect(jsonPath("$[2].temperature").isNumber());
//     }
// }
