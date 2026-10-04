// package com.astra.controller;

// import com.astra.model.Satellite;
// import com.astra.service.SatelliteCommandService;
// import org.junit.jupiter.api.Test;
// import org.springframework.test.web.servlet.setup.MockMvcBuilders;
// import java.util.Optional;
// import static org.mockito.Mockito.*;
// import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
// import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// class SatelliteCommandControllerTest {
//     private final SatelliteCommandService service = mock(SatelliteCommandService.class);

//     @Test
//     void temperatureCommandReturnsUpdatedSatellite() throws Exception {
//         Satellite satellite = new Satellite(); satellite.setId(1L); satellite.setTemperature(-25.0);
//         when(service.changeTemperature(1L, -25.0)).thenReturn(Optional.of(satellite));
//         MockMvcBuilders.standaloneSetup(new SatelliteCommandController(service)).build()
//                 .perform(put("/api/satellites/1/commands/temperature").param("temperature", "-25"))
//                 .andExpect(status().isOk())
//                 .andExpect(jsonPath("$.id").value(1))
//                 .andExpect(jsonPath("$.temperature").value(-25.0));
//         verify(service).changeTemperature(1L, -25.0);
//     }

//     @Test
//     void missingSatelliteReturns404() throws Exception {
//         when(service.deployPayload(99L)).thenReturn(Optional.empty());
//         MockMvcBuilders.standaloneSetup(new SatelliteCommandController(service)).build()
//                 .perform(put("/api/satellites/99/commands/deploy-payload"))
//                 .andExpect(status().isNotFound());
//     }

//     @Test
//     void missingOrMalformedTemperatureReturns400WithoutCallingService() throws Exception {
//         var mvc = MockMvcBuilders.standaloneSetup(new SatelliteCommandController(service)).build();
//         mvc.perform(put("/api/satellites/1/commands/temperature")).andExpect(status().isBadRequest());
//         mvc.perform(put("/api/satellites/1/commands/temperature").param("temperature", "hot"))
//                 .andExpect(status().isBadRequest());
//         verifyNoInteractions(service);
//     }
// }
