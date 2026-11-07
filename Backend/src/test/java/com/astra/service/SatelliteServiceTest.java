package com.astra.service;

import com.astra.dto.CreateSatelliteRequest;
import com.astra.model.GroundStation;
import com.astra.model.OrbitAltitudeType;
import com.astra.model.OrbitPathType;
import com.astra.model.Satellite;
import com.astra.model.Scenario;
import com.astra.model.SimulationMode;
import com.astra.model.SimulationSession;
import com.astra.model.SimulationStatus;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.GroundStationRepository;
import com.astra.repository.SatelliteRepository;
import com.astra.repository.ScenarioRepository;
import com.astra.service.scenario.ScenarioEngine;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.server.ResponseStatusException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SatelliteServiceTest {
    private final SatelliteRepository repository = mock(SatelliteRepository.class);
    private final ContactWindowRepository contactWindows = mock(ContactWindowRepository.class);
    private final OrbitalSimulationService orbit = mock(OrbitalSimulationService.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final GroundStationRepository groundStations = mock(GroundStationRepository.class);
    private final ScenarioRepository scenarios = mock(ScenarioRepository.class);
    private final ScenarioEngine scenarioEngine = mock(ScenarioEngine.class);
    private final SatelliteService service = new SatelliteService(repository, contactWindows, orbit, eventPublisher, groundStations, scenarios, scenarioEngine);
    private final GroundStation johnson = groundStation(1L, "Johnson Space Center");

    @BeforeEach
    void stubLaunchSites() {
        when(groundStations.findByNameIgnoreCase("Johnson Space Center")).thenReturn(List.of(johnson));
    }

    private static GroundStation groundStation(Long id, String name) {
        GroundStation groundStation = new GroundStation();
        groundStation.setId(id);
        groundStation.setName(name);
        groundStation.setLatitude(29.5593);
        groundStation.setLongitude(-95.09);
        groundStation.setAltitude(0.0);
        return groundStation;
    }

    // Every satellite must launch from a ground station
    private static CreateSatelliteRequest request(String name, OrbitAltitudeType altitudeType, OrbitPathType pathType,
            Double semiMajorAxis, Double eccentricity, Double inclination, Double argumentOfPerigee) {
        CreateSatelliteRequest request = CreateSatelliteRequest.of(name, 100.0, altitudeType, pathType, semiMajorAxis, eccentricity, inclination, argumentOfPerigee, null, null);
        request.setLaunchSite("Johnson Space Center");
        return request;
    }

    @Test
    void creationInitializesOrbitAfterSavingAndReturnsTemperature() {
        CreateSatelliteRequest request = request("Test satellite", OrbitAltitudeType.LEO, OrbitPathType.INCLINED, null, null, null, null);
        when(repository.save(any(Satellite.class))).thenAnswer(call -> {
            Satellite satellite = call.getArgument(0);
            satellite.setId(1L);
            return satellite;
        });
        doAnswer(call -> {
            Satellite satellite = call.getArgument(0);
            assertEquals(1L, satellite.getId());
            satellite.setTemperature(22.0);
            return null;
        }).when(orbit).initializeSatellite(any(Satellite.class));
        assertEquals(22.0, service.createSatellite(request).getTemperature());
        var order = inOrder(repository, orbit);
        order.verify(repository).save(any(Satellite.class));
        order.verify(orbit).initializeSatellite(any(Satellite.class));
        order.verify(repository).save(any(Satellite.class));
        verify(eventPublisher).publishEvent(any(PassPredictionRefreshRequested.class));
    }

    @Test
    void creationUsesStandardAltitudeAndPathParameters() {
        CreateSatelliteRequest request = request("Standard satellite", OrbitAltitudeType.GEO, OrbitPathType.POLAR, null, null, null, null);
        when(repository.save(any(Satellite.class))).thenAnswer(call -> call.getArgument(0));

        Satellite created = service.createSatellite(request);

        assertAll(
                () -> assertEquals(42_164_137.0, created.getSemiMajorAxis()),
                () -> assertEquals(0.0, created.getEccentricity()),
                () -> assertEquals(90.0, created.getInclination()),
                () -> assertEquals(0.0, created.getArgumentOfPerigee()),
                () -> assertEquals(10.0, created.getPayloadMass()),
                () -> assertSame(johnson, created.getLaunchSite()));
        verify(orbit).placeAboveLaunchSite(created, johnson);
    }

    @Test
    void freePlayCannotUseScenarioSeededLaunchSites() {
        SimulationSession session = new SimulationSession(null, SimulationMode.FREE_PLAY, SimulationStatus.ACTIVE);
        session.setId(UUID.randomUUID());
        GroundStation scenarioStation = groundStation(2L, "Kennedy Space Center");
        when(groundStations.findByNameIgnoreCase("Kennedy Space Center")).thenReturn(List.of(scenarioStation));
        CreateSatelliteRequest request = request("Freeplay satellite", OrbitAltitudeType.LEO,
                OrbitPathType.INCLINED, null, null, null, null);
        request.setLaunchSite("Kennedy Space Center");

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.createSatellite(request, session));

        assertEquals("launchSite 'Kennedy Space Center' is not an existing ground station", exception.getReason());
        verify(repository, never()).save(any());
        verifyNoInteractions(orbit);
    }

    @Test
    void creationRequiresCustomElementsAndRejectsStandardOverrides() {
        CreateSatelliteRequest missingCustomParameters = request("Custom satellite", OrbitAltitudeType.CUSTOM, OrbitPathType.CUSTOM, null, null, null, null);
        CreateSatelliteRequest standardWithOverride = request("Standard satellite", OrbitAltitudeType.LEO, OrbitPathType.EQUATORIAL, 7_000_000.0, null, null, null);

        ResponseStatusException missing = assertThrows(ResponseStatusException.class,
            () -> service.createSatellite(missingCustomParameters));
        ResponseStatusException override = assertThrows(ResponseStatusException.class,
            () -> service.createSatellite(standardWithOverride));

        assertAll(
            () -> assertEquals(400, missing.getStatusCode().value()),
            () -> assertTrue(missing.getReason().contains("orbitAltitudeType=CUSTOM requires [semiMajorAxis]")),
            () -> assertTrue(missing.getReason().contains("orbitPathType=CUSTOM requires")),
            () -> assertTrue(missing.getReason().contains("semiMajorAxis")),
            () -> assertTrue(missing.getReason().contains("eccentricity")),
            () -> assertTrue(missing.getReason().contains("inclination")),
            () -> assertTrue(missing.getReason().contains("argumentOfPerigee")),
            () -> assertEquals(400, override.getStatusCode().value()),
            () -> verifyNoInteractions(repository, orbit, eventPublisher));
    }

            @Test
            void missingCustomParametersNameOnlyTheirSelectedOrbitCategory() {
            CreateSatelliteRequest missingAltitude = request("Custom altitude", OrbitAltitudeType.CUSTOM, OrbitPathType.POLAR, null, null, null, null);
            CreateSatelliteRequest missingPath = request("Custom path", OrbitAltitudeType.LEO, OrbitPathType.CUSTOM, null, null, null, null);

            ResponseStatusException altitudeError = assertThrows(ResponseStatusException.class,
                () -> service.createSatellite(missingAltitude));
            ResponseStatusException pathError = assertThrows(ResponseStatusException.class,
                () -> service.createSatellite(missingPath));

            assertAll(
                () -> assertTrue(altitudeError.getReason().contains("orbitAltitudeType=CUSTOM requires [semiMajorAxis]")),
                () -> assertFalse(altitudeError.getReason().contains("orbitPathType=CUSTOM")),
                () -> assertTrue(pathError.getReason().contains("orbitPathType=CUSTOM requires [eccentricity, inclination, argumentOfPerigee]")),
                () -> assertFalse(pathError.getReason().contains("orbitAltitudeType=CUSTOM")));
            }

    @Test
    void creationAcceptsCustomAltitudeAndPathElements() {
        CreateSatelliteRequest request = request("Custom satellite", OrbitAltitudeType.CUSTOM, OrbitPathType.CUSTOM,
                8_000_000.0, 0.1, 30.0, 40.0);
        when(repository.save(any(Satellite.class))).thenAnswer(call -> call.getArgument(0));

        Satellite created = service.createSatellite(request);

        assertAll(
            () -> assertEquals(8_000_000.0, created.getSemiMajorAxis()),
            () -> assertEquals(0.1, created.getEccentricity()),
            () -> assertEquals(30.0, created.getInclination()),
            () -> assertEquals(40.0, created.getArgumentOfPerigee()));
    }

    @Test
    void creationRequiresAnExistingLaunchSite() {
        CreateSatelliteRequest missing = request("No site", OrbitAltitudeType.LEO, OrbitPathType.POLAR,
                null, null, null, null);
        missing.setLaunchSite(" ");
        CreateSatelliteRequest unknown = request("Unknown site", OrbitAltitudeType.LEO, OrbitPathType.POLAR,
                null, null, null, null);
        unknown.setLaunchSite("Area 51");

        ResponseStatusException missingError = assertThrows(ResponseStatusException.class,
                () -> service.createSatellite(missing));
        ResponseStatusException unknownError = assertThrows(ResponseStatusException.class,
                () -> service.createSatellite(unknown));

        assertAll(
                () -> assertEquals("launchSite is required", missingError.getReason()),
                () -> assertEquals("launchSite 'Area 51' is not an existing ground station", unknownError.getReason()),
                () -> verifyNoInteractions(repository, orbit, eventPublisher));
    }

    @Test
    void launchSiteIsMatchedByNameIgnoringCaseAndSurroundingSpaces() {
        when(groundStations.findByNameIgnoreCase("johnson space center")).thenReturn(List.of(johnson));
        when(repository.save(any(Satellite.class))).thenAnswer(call -> call.getArgument(0));
        CreateSatelliteRequest request = request("Lower case", OrbitAltitudeType.LEO, OrbitPathType.POLAR,
                null, null, null, null);
        request.setLaunchSite("  johnson space center ");

        assertSame(johnson, service.createSatellite(request).getLaunchSite());
    }

    @Test
    void ambiguousLaunchSiteNameIsRejected() {
        when(groundStations.findByNameIgnoreCase("Houston"))
                .thenReturn(List.of(groundStation(1L, "Houston"), groundStation(2L, "HOUSTON")));
        CreateSatelliteRequest request = request("Ambiguous", OrbitAltitudeType.LEO, OrbitPathType.POLAR,
                null, null, null, null);
        request.setLaunchSite("Houston");

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.createSatellite(request));

        assertEquals("launchSite 'Houston' matches 2 ground stations; rename them so the launch site is unambiguous",
                exception.getReason());
        verifyNoInteractions(repository, orbit);
    }

    @Test
    void creationRejectsRaanAndMeanAnomalyBecauseTheLaunchSiteSetsThem() {
        CreateSatelliteRequest withRaan = CreateSatelliteRequest.of("Custom", 100.0, OrbitAltitudeType.LEO,
                OrbitPathType.CUSTOM, null, 0.0, 30.0, 0.0, 10.0, null);
        withRaan.setLaunchSite("Johnson Space Center");
        CreateSatelliteRequest withMeanAnomaly = CreateSatelliteRequest.of("Custom", 100.0, OrbitAltitudeType.LEO,
                OrbitPathType.CUSTOM, null, 0.0, 30.0, 0.0, null, 10.0);
        withMeanAnomaly.setLaunchSite("Johnson Space Center");

        assertAll(
                () -> assertEquals("raan is determined by the launch site and may not be supplied",
                        assertThrows(ResponseStatusException.class, () -> service.createSatellite(withRaan)).getReason()),
                () -> assertEquals("meanAnomaly is determined by the launch site and may not be supplied",
                        assertThrows(ResponseStatusException.class, () -> service.createSatellite(withMeanAnomaly))
                                .getReason()),
                () -> verifyNoInteractions(repository, orbit, eventPublisher));
    }

    @Test
    void unreachableLaunchSiteReturnsBadRequestBeforeSaving() {
        CreateSatelliteRequest request = request("Too shallow", OrbitAltitudeType.LEO, OrbitPathType.CUSTOM,
                null, 0.0, 10.0, 0.0);
        doThrow(new IllegalArgumentException("inclination 10.00 degrees cannot pass over Johnson Space Center"))
                .when(orbit).placeAboveLaunchSite(any(Satellite.class), eq(johnson));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.createSatellite(request));

        assertEquals(400, exception.getStatusCode().value());
        assertTrue(exception.getReason().contains("cannot pass over Johnson Space Center"));
        verify(repository, never()).save(any());
    }

    @Test
    void creationWithScenarioStartsMissionAfterSaving() {
        Scenario scenario = new Scenario();
        scenario.setName("Texas deployment");
        scenario.setLaunchSite(johnson);
        when(scenarios.findById(5L)).thenReturn(Optional.of(scenario));
        when(repository.save(any(Satellite.class))).thenAnswer(call -> {
            Satellite satellite = call.getArgument(0);
            satellite.setId(1L);
            return satellite;
        });
        CreateSatelliteRequest request = request("Mission satellite", OrbitAltitudeType.LEO, OrbitPathType.INCLINED,
                null, null, null, null);
        request.setScenarioId(5L);

        Satellite created = service.createSatellite(request);

        var order = inOrder(repository, orbit, scenarioEngine);
        order.verify(orbit).placeAboveLaunchSite(created, johnson);
        order.verify(repository).save(created);
        order.verify(scenarioEngine).startMission(created, scenario);
    }

    @Test
    void scenarioRejectsSatelliteLaunchedFromTheWrongSite() {
        Scenario scenario = new Scenario();
        scenario.setName("Florida deployment");
        scenario.setLaunchSite(groundStation(2L, "Kennedy Space Center"));
        when(scenarios.findById(5L)).thenReturn(Optional.of(scenario));
        CreateSatelliteRequest request = request("Wrong site", OrbitAltitudeType.LEO, OrbitPathType.INCLINED,
                null, null, null, null);
        request.setScenarioId(5L);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.createSatellite(request));

        assertEquals("Scenario 'Florida deployment' must launch from Kennedy Space Center",
                exception.getReason());
        verifyNoInteractions(repository, scenarioEngine);
    }

    @Test
    void creationRejectsStandardHighlyEllipticalOrbitThatIntersectsEarth() {
        CreateSatelliteRequest request = request("Elliptical satellite", OrbitAltitudeType.LEO, OrbitPathType.HIGHLY_ELLIPTICAL, null, null, null, null);
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.createSatellite(request));
        assertAll(() -> assertEquals(400, error.getStatusCode().value()), () -> assertTrue(error.getReason().contains("semiMajorAxis and eccentricity must place the orbit perigee above Earth's equatorial radius")), () -> verifyNoInteractions(repository, orbit, eventPublisher));
    }

        @Test
        void creationRejectsInvalidCustomOrbitalElements() {
                CreateSatelliteRequest[] invalidRequests = {
                request("Too small", OrbitAltitudeType.CUSTOM, OrbitPathType.EQUATORIAL, 160.0, null, null, null),
                request("Invalid eccentricity", OrbitAltitudeType.CUSTOM, OrbitPathType.CUSTOM, 8_000_000.0, 1.0, 30.0, 40.0),
                request("Invalid inclination", OrbitAltitudeType.CUSTOM, OrbitPathType.CUSTOM, 8_000_000.0, 0.1, 181.0, 40.0),
                request("Invalid argument", OrbitAltitudeType.CUSTOM, OrbitPathType.CUSTOM, 8_000_000.0, 0.1, 30.0, 360.0),
                request("Earth-intersecting", OrbitAltitudeType.CUSTOM, OrbitPathType.CUSTOM, 7_000_000.0, 0.1, 30.0, 40.0)
                };
                String[] expectedMessages = {
                "semiMajorAxis must be finite and greater than",
                "eccentricity must be finite and in the range [0, 1)",
                "inclination must be finite and in the range [0, 180] degrees",
                "argumentOfPerigee must be finite and in the range [0, 360) degrees",
                "orbit perigee above Earth's equatorial radius"
                };

                for (int index = 0; index < invalidRequests.length; index++) {
                CreateSatelliteRequest invalidRequest = invalidRequests[index];
                String expectedMessage = expectedMessages[index];
                ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                        () -> service.createSatellite(invalidRequest));
                assertEquals(400, exception.getStatusCode().value());
                assertTrue(exception.getReason().contains(expectedMessage));
                }

                verifyNoInteractions(repository, orbit, eventPublisher);
        }

    @Test
    void updatePreservesSimulationAndDeploymentState() {
        Satellite existing = new Satellite();
        existing.setId(1L);
        existing.setTemperature(-10.0);
        existing.setPayloadDeployed(true);
        Satellite changes = new Satellite();
        changes.setName("Updated");
        changes.setMass(120.0);
        changes.setAltitude(500_000.0);
        changes.setVelocity(7500.0);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);
        assertSame(existing, service.updateSatellite(1L, changes).orElseThrow());
        assertAll(
                () -> assertEquals("Updated", existing.getName()),
                () -> assertEquals(120.0, existing.getMass()),
                () -> assertEquals(500_000.0, existing.getAltitude()),
                () -> assertEquals(7500.0, existing.getVelocity()),
                () -> assertEquals(-10.0, existing.getTemperature()),
                () -> assertTrue(existing.getPayloadDeployed()));
    }

    @Test
    void missingUpdateAndDeleteDoNotWrite() {
        when(repository.findById(1L)).thenReturn(Optional.empty());
        assertTrue(service.updateSatellite(1L, new Satellite()).isEmpty());
        assertFalse(service.deleteSatellite(1L));
        verify(repository, never()).save(any());
        verify(repository, never()).deleteById(any());
        verifyNoInteractions(contactWindows, orbit, eventPublisher);
    }

    @Test
    void existingSatelliteCanBeDeleted() {
        when(repository.existsById(1L)).thenReturn(true);
        assertTrue(service.deleteSatellite(1L));
        var order = inOrder(contactWindows, repository, orbit, eventPublisher);
        order.verify(contactWindows).deleteBySatelliteId(1L);
        verify(scenarioEngine).removeMission(1L);
        order.verify(repository).deleteById(1L);
        order.verify(orbit).removeSatellite(1L);
        order.verify(eventPublisher).publishEvent(any(PassPredictionRefreshRequested.class));
    }
}
