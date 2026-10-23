package com.astra.service;

import com.astra.dto.CreateSatelliteRequest;
import com.astra.model.OrbitAltitudeType;
import com.astra.model.OrbitPathType;
import com.astra.model.Satellite;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.SatelliteRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.server.ResponseStatusException;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SatelliteServiceTest {
    private final SatelliteRepository repository = mock(SatelliteRepository.class);
    private final ContactWindowRepository contactWindows = mock(ContactWindowRepository.class);
    private final OrbitalSimulationService orbit = mock(OrbitalSimulationService.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final SatelliteService service = new SatelliteService(repository, contactWindows, orbit, eventPublisher);

    @Test
    void creationInitializesOrbitAfterSavingAndReturnsTemperature() {
        CreateSatelliteRequest request = CreateSatelliteRequest.of(
            "Test satellite", 100.0, OrbitAltitudeType.LEO, OrbitPathType.INCLINED,
            null, null, null, null, null, null);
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
        CreateSatelliteRequest request = CreateSatelliteRequest.of(
                "Standard satellite", 100.0, OrbitAltitudeType.GEO, OrbitPathType.POLAR,
                null, null, null, null, null, null);
        when(repository.save(any(Satellite.class))).thenAnswer(call -> call.getArgument(0));

        Satellite created = service.createSatellite(request);

        assertAll(
                () -> assertEquals(42_164_137.0, created.getSemiMajorAxis()),
                () -> assertEquals(0.0, created.getEccentricity()),
                () -> assertEquals(90.0, created.getInclination()),
                () -> assertEquals(0.0, created.getArgumentOfPerigee()),
                () -> assertEquals(0.0, created.getRaan()),
                () -> assertEquals(0.0, created.getMeanAnomaly()));
    }

    @Test
    void creationRequiresCustomElementsAndRejectsStandardOverrides() {
        CreateSatelliteRequest missingCustomParameters = CreateSatelliteRequest.of(
            "Custom satellite", 100.0, OrbitAltitudeType.CUSTOM, OrbitPathType.CUSTOM,
                null, null, null, null, null, null);
        CreateSatelliteRequest standardWithOverride = CreateSatelliteRequest.of(
                "Standard satellite", 100.0, OrbitAltitudeType.LEO, OrbitPathType.EQUATORIAL,
                7_000_000.0, null, null, null, null, null);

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
            () -> assertTrue(missing.getReason().contains("raan")),
            () -> assertTrue(missing.getReason().contains("meanAnomaly")),
            () -> assertEquals(400, override.getStatusCode().value()),
            () -> verifyNoInteractions(repository, orbit, eventPublisher));
    }

            @Test
            void missingCustomParametersNameOnlyTheirSelectedOrbitCategory() {
            CreateSatelliteRequest missingAltitude = CreateSatelliteRequest.of(
                "Custom altitude", 100.0, OrbitAltitudeType.CUSTOM, OrbitPathType.POLAR,
                null, null, null, null, null, null);
            CreateSatelliteRequest missingPath = CreateSatelliteRequest.of(
                "Custom path", 100.0, OrbitAltitudeType.LEO, OrbitPathType.CUSTOM,
                null, null, null, null, null, null);

            ResponseStatusException altitudeError = assertThrows(ResponseStatusException.class,
                () -> service.createSatellite(missingAltitude));
            ResponseStatusException pathError = assertThrows(ResponseStatusException.class,
                () -> service.createSatellite(missingPath));

            assertAll(
                () -> assertTrue(altitudeError.getReason().contains("orbitAltitudeType=CUSTOM requires [semiMajorAxis]")),
                () -> assertFalse(altitudeError.getReason().contains("orbitPathType=CUSTOM")),
                () -> assertTrue(pathError.getReason().contains("orbitPathType=CUSTOM requires [eccentricity, inclination, argumentOfPerigee, raan, meanAnomaly]")),
                () -> assertFalse(pathError.getReason().contains("orbitAltitudeType=CUSTOM")));
            }

    @Test
    void creationAcceptsCustomAltitudeAndPathElements() {
        CreateSatelliteRequest request = CreateSatelliteRequest.of(
                "Custom satellite", 100.0, OrbitAltitudeType.CUSTOM, OrbitPathType.CUSTOM,
                8_000_000.0, 0.1, 30.0, 40.0, 50.0, 60.0);
        when(repository.save(any(Satellite.class))).thenAnswer(call -> call.getArgument(0));

        Satellite created = service.createSatellite(request);

        assertAll(
            () -> assertEquals(8_000_000.0, created.getSemiMajorAxis()),
            () -> assertEquals(0.1, created.getEccentricity()),
            () -> assertEquals(30.0, created.getInclination()),
            () -> assertEquals(40.0, created.getArgumentOfPerigee()),
            () -> assertEquals(50.0, created.getRaan()),
            () -> assertEquals(60.0, created.getMeanAnomaly()));
    }

    @Test
    void creationRejectsStandardHighlyEllipticalOrbitThatIntersectsEarth() {
        CreateSatelliteRequest request = CreateSatelliteRequest.of(
                "Elliptical satellite", 100.0, OrbitAltitudeType.LEO, OrbitPathType.HIGHLY_ELLIPTICAL,
                null, null, null, null, null, null);

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.createSatellite(request));

        assertAll(
                () -> assertEquals(400, error.getStatusCode().value()),
                () -> assertTrue(error.getReason().contains(
                        "semiMajorAxis and eccentricity must place the orbit perigee above Earth's equatorial radius")),
                () -> verifyNoInteractions(repository, orbit, eventPublisher));
    }

            @Test
            void creationRejectsInvalidCustomOrbitalElements() {
            CreateSatelliteRequest[] invalidRequests = {
                CreateSatelliteRequest.of("Too small", 100.0, OrbitAltitudeType.CUSTOM, OrbitPathType.EQUATORIAL,
                    160.0, null, null, null, null, null),
                CreateSatelliteRequest.of("Invalid eccentricity", 100.0, OrbitAltitudeType.CUSTOM, OrbitPathType.CUSTOM,
                    8_000_000.0, 1.0, 30.0, 40.0, 50.0, 60.0),
                CreateSatelliteRequest.of("Invalid inclination", 100.0, OrbitAltitudeType.CUSTOM, OrbitPathType.CUSTOM,
                    8_000_000.0, 0.1, 181.0, 40.0, 50.0, 60.0),
                CreateSatelliteRequest.of("Invalid argument", 100.0, OrbitAltitudeType.CUSTOM, OrbitPathType.CUSTOM,
                    8_000_000.0, 0.1, 30.0, 360.0, 50.0, 60.0),
                CreateSatelliteRequest.of("Invalid RAAN", 100.0, OrbitAltitudeType.CUSTOM, OrbitPathType.CUSTOM,
                    8_000_000.0, 0.1, 30.0, 40.0, -1.0, 60.0),
                CreateSatelliteRequest.of("Invalid anomaly", 100.0, OrbitAltitudeType.CUSTOM, OrbitPathType.CUSTOM,
                    8_000_000.0, 0.1, 30.0, 40.0, 50.0, 360.0),
                CreateSatelliteRequest.of("Earth-intersecting", 100.0, OrbitAltitudeType.CUSTOM, OrbitPathType.CUSTOM,
                    7_000_000.0, 0.1, 30.0, 40.0, 50.0, 60.0)
            };
            String[] expectedMessages = {
                "semiMajorAxis must be finite and greater than",
                "eccentricity must be finite and in the range [0, 1)",
                "inclination must be finite and in the range [0, 180] degrees",
                "argumentOfPerigee must be finite and in the range [0, 360) degrees",
                "raan must be finite and in the range [0, 360) degrees",
                "meanAnomaly must be finite and in the range [0, 360) degrees",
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
        order.verify(repository).deleteById(1L);
        order.verify(orbit).removeSatellite(1L);
        order.verify(eventPublisher).publishEvent(any(PassPredictionRefreshRequested.class));
    }
}
