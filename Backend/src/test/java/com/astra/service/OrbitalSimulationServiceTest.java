package com.astra.service;

import com.astra.config.OrekitConfig;
import com.astra.model.Satellite;
import com.astra.repository.SatelliteRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class OrbitalSimulationServiceTest {
    @BeforeAll
    static void loadOrekit() {
        new OrekitConfig().initializeOrekit();
    }

    @Test
    void orbitPathContainsClosedEarthFixedSamples() {
        Satellite satellite = new Satellite();
        satellite.setId(1L);
        satellite.setSemiMajorAxis(6_771_000.0);
        satellite.setEccentricity(0.001);
        satellite.setInclination(51.6);
        satellite.setArgumentOfPerigee(0.0);
        satellite.setRaan(0.0);
        satellite.setMeanAnomaly(0.0);
        var service = new OrbitalSimulationService(mock(SatelliteRepository.class));
        service.initializeSatellite(satellite);

        var path = service.getOrbitPath(1L);

        assertEquals(121, path.size());
        assertSame(path, service.getOrbitPath(1L));
        assertEquals(path.get(0).x(), path.get(path.size() - 1).x(), 1.0);
        assertEquals(path.get(0).y(), path.get(path.size() - 1).y(), 1.0);
        assertEquals(path.get(0).z(), path.get(path.size() - 1).z(), 1.0);
        assertTrue(path.stream().allMatch(point -> Double.isFinite(point.x())
                && Double.isFinite(point.y()) && Double.isFinite(point.z())));

        service.removeSatellite(1L);
        assertTrue(service.getOrbitPath(1L).isEmpty());
    }
}