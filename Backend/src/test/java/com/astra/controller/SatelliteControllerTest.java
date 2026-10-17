package com.astra.controller;

import com.astra.dto.CreateSatelliteRequest;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.SatelliteRepository;
import com.astra.model.Satellite;
import com.astra.service.OrbitalSimulationService;
import com.astra.service.SatelliteService;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.mock;

class SatelliteControllerTest {
    private final SatelliteService satelliteService = mock(SatelliteService.class);

    @Test
    void batteryLevelOutsideCreationRangeReturnsBadRequestBeforeSaving() throws Exception {
        SatelliteRepository repository = mock(SatelliteRepository.class);
        OrbitalSimulationService orbit = mock(OrbitalSimulationService.class);
        SatelliteService realService = new SatelliteService(repository,
                mock(ContactWindowRepository.class), orbit, mock(ApplicationEventPublisher.class));
        var mvc = MockMvcBuilders.standaloneSetup(new SatelliteController(realService)).build();

        for (String batteryLevel : new String[] {"-1", "0", "0.99", "100.01", "101", "\"NaN\"", "\"Infinity\""}) {
            mvc.perform(post("/api/satellites")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"orbitAltitudeType\":\"LEO\",\"orbitPathType\":\"POLAR\","
                            + "\"batteryLevel\":" + batteryLevel + "}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("batteryLevel must be between 1 and 100 inclusive"));
        }
        org.mockito.Mockito.verifyNoInteractions(repository, orbit);
    }

    @Test
    void creationPersistsBatteryLevelIncludingRangeBoundaries() throws Exception {
        SatelliteRepository repository = mock(SatelliteRepository.class);
        when(repository.save(any(Satellite.class))).thenAnswer(call -> call.getArgument(0));
        SatelliteService realService = new SatelliteService(repository,
                mock(ContactWindowRepository.class), mock(OrbitalSimulationService.class),
                mock(ApplicationEventPublisher.class));
        var mvc = MockMvcBuilders.standaloneSetup(new SatelliteController(realService)).build();

        for (double batteryLevel : new double[] {1.0, 50.5, 100.0}) {
            mvc.perform(post("/api/satellites")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"orbitAltitudeType\":\"LEO\",\"orbitPathType\":\"POLAR\","
                            + "\"batteryLevel\":" + batteryLevel + "}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.batteryLevel").value(batteryLevel));
        }
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.times(6)).save(
                org.mockito.ArgumentMatchers.argThat(satellite -> satellite.getBatteryLevel() != null));
    }

    @Test
    void successfulSatelliteCreationReturns201() throws Exception {
        Satellite createdSatellite = new Satellite();
        createdSatellite.setName("Created satellite");
        when(satelliteService.createSatellite(any(CreateSatelliteRequest.class))).thenReturn(createdSatellite);
        var mvc = MockMvcBuilders.standaloneSetup(new SatelliteController(satelliteService)).build();

        mvc.perform(post("/api/satellites")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Created satellite\",\"mass\":100,"
                        + "\"orbitAltitudeType\":\"LEO\",\"orbitPathType\":\"POLAR\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Created satellite"));
    }

    @Test
    void customOrbitValidationReturnsMissingParametersInResponse() throws Exception {
        String message = "Missing required parameters: orbitAltitudeType=CUSTOM requires [semiMajorAxis]; "
                + "orbitPathType=CUSTOM requires [eccentricity, inclination, argumentOfPerigee, raan, meanAnomaly]";
        when(satelliteService.createSatellite(any(CreateSatelliteRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, message));
        var mvc = MockMvcBuilders.standaloneSetup(new SatelliteController(satelliteService)).build();

        mvc.perform(post("/api/satellites")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Test\",\"mass\":100,\"orbitAltitudeType\":\"CUSTOM\",\"orbitPathType\":\"CUSTOM\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void predefinedOrbitTypesRejectAllCustomOrbitParameters() throws Exception {
        SatelliteService realService = new SatelliteService(
                mock(SatelliteRepository.class),
                mock(ContactWindowRepository.class),
                mock(OrbitalSimulationService.class),
                mock(ApplicationEventPublisher.class));
        var mvc = MockMvcBuilders.standaloneSetup(new SatelliteController(realService)).build();
        String completeOrbitBody = """
                {
                  "name": "ASTRA-POLAR-LEO-2",
                  "mass": 500.0,
                  "orbitAltitudeType": "LEO",
                  "orbitPathType": "POLAR",
                  "semiMajorAxis": 6878137.0,
                  "eccentricity": 0.001,
                  "inclination": 90.0,
                  "argumentOfPerigee": 0.0,
                  "raan": 0.0,
                  "meanAnomaly": 0.0,
                  "payloadDeployed": false,
                  "solarPanelsDeployed": false,
                  "temperature": 20.0,
                  "batteryLevel": 100.0
                }
                """;

        mvc.perform(post("/api/satellites")
                .contentType(MediaType.APPLICATION_JSON)
                .content(completeOrbitBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("semiMajorAxis may only be supplied when orbitAltitudeType is CUSTOM"));

        String[] parameters = {
                "semiMajorAxis", "eccentricity", "inclination",
                "argumentOfPerigee", "raan", "meanAnomaly"
        };

        for (String parameter : parameters) {
            String typeField = parameter.equals("semiMajorAxis") ? "orbitAltitudeType" : "orbitPathType";
            for (String value : new String[] {"1.0", "null"}) {
                String body = "{\"name\":\"Test\",\"mass\":100,"
                        + "\"orbitAltitudeType\":\"LEO\",\"orbitPathType\":\"EQUATORIAL\","
                        + "\"" + parameter + "\":" + value + "}";

                mvc.perform(post("/api/satellites")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.message")
                                .value(parameter + " may only be supplied when " + typeField + " is CUSTOM"));
            }
        }
    }

    @Test
    void customAltitudeBelowEarthRadiusReturnsBadRequest() throws Exception {
        SatelliteService realService = new SatelliteService(
                mock(SatelliteRepository.class),
                mock(ContactWindowRepository.class),
                mock(OrbitalSimulationService.class),
                mock(ApplicationEventPublisher.class));
        var mvc = MockMvcBuilders.standaloneSetup(new SatelliteController(realService)).build();

        mvc.perform(post("/api/satellites")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Too low\",\"mass\":500,"
                        + "\"orbitAltitudeType\":\"CUSTOM\",\"orbitPathType\":\"EQUATORIAL\","
                        + "\"semiMajorAxis\":160}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value(org.hamcrest.Matchers.containsString("semiMajorAxis must be finite and greater than")));
    }

    @Test
    void invalidCustomOrbitParametersReturnRangesInBadRequestMessage() throws Exception {
        SatelliteService realService = new SatelliteService(
                mock(SatelliteRepository.class),
                mock(ContactWindowRepository.class),
                mock(OrbitalSimulationService.class),
                mock(ApplicationEventPublisher.class));
        var mvc = MockMvcBuilders.standaloneSetup(new SatelliteController(realService)).build();
        String body = """
                {
                  "name": "Invalid custom orbit",
                  "mass": 500,
                  "orbitAltitudeType": "CUSTOM",
                  "orbitPathType": "CUSTOM",
                  "semiMajorAxis": 160,
                  "eccentricity": 1.0,
                  "inclination": 181,
                  "argumentOfPerigee": 360,
                  "raan": -1,
                  "meanAnomaly": 360
                }
                """;

        mvc.perform(post("/api/satellites")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message",
                        org.hamcrest.Matchers.containsString("semiMajorAxis must be finite and greater than")))
                .andExpect(jsonPath("$.message",
                        org.hamcrest.Matchers.containsString("eccentricity must be finite and in the range [0, 1)")))
                .andExpect(jsonPath("$.message",
                        org.hamcrest.Matchers.containsString("inclination must be finite and in the range [0, 180] degrees")))
                .andExpect(jsonPath("$.message",
                        org.hamcrest.Matchers.containsString("argumentOfPerigee must be finite and in the range [0, 360) degrees")))
                .andExpect(jsonPath("$.message",
                        org.hamcrest.Matchers.containsString("raan must be finite and in the range [0, 360) degrees")))
                .andExpect(jsonPath("$.message",
                        org.hamcrest.Matchers.containsString("meanAnomaly must be finite and in the range [0, 360) degrees")));
    }
}
