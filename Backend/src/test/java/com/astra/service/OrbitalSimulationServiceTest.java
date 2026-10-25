package com.astra.service;

import com.astra.config.OrekitConfig;
import com.astra.model.Satellite;
import com.astra.repository.SatelliteRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.IERSConventions;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OrbitalSimulationServiceTest {
    @BeforeAll
    static void loadOrekit() {
        new OrekitConfig().initializeOrekit();
    }

    @Test
    void highlyEllipticalOrbitPathUsesUniformTrueAnomalySamples() {
        // Initialize the satellie with a highly elliptical orbit.
        Satellite satellite = new Satellite();
        satellite.setId(1L);
        satellite.setSemiMajorAxis(26_378_137.0);
        satellite.setEccentricity(0.7);
        satellite.setInclination(63.4);
        satellite.setArgumentOfPerigee(270.0);
        satellite.setRaan(45.0);
        satellite.setMeanAnomaly(0.0);

        // Initialize the service and generate the orbit path.
        var service = new OrbitalSimulationService(mock(SatelliteRepository.class));
        service.initializeSatellite(satellite);

        var path = service.getOrbitPath(1L);
        AbsoluteDate currentDate = service.getCurrentSimulationDate(1L);
        Frame inertialFrame = FramesFactory.getEME2000();
        Frame earthFrame = FramesFactory.getITRF(IERSConventions.IERS_2010, true);
        KeplerianOrbit currentOrbit = new KeplerianOrbit(service.getPropagator(1L).propagate(currentDate).getOrbit());
        int segments = 612;

        assertEquals(segments + 1, path.size());
        assertSame(path, service.getOrbitPath(1L));
        var inertialToEarthFixed = inertialFrame.getTransformTo(earthFrame, currentDate);
        for (int index = 0; index < path.size(); index++) {
            double trueAnomaly = currentOrbit.getTrueAnomaly() + 2.0 * Math.PI * index / segments;
            KeplerianOrbit sampleOrbit = new KeplerianOrbit(
                    currentOrbit.getA(),
                    currentOrbit.getE(),
                    currentOrbit.getI(),
                    currentOrbit.getPerigeeArgument(),
                    currentOrbit.getRightAscensionOfAscendingNode(),
                    trueAnomaly,
                    PositionAngleType.TRUE,
                    inertialFrame,
                    currentDate,
                    currentOrbit.getMu());
            var inertialPosition = sampleOrbit.getPosition(inertialFrame);
            var expectedPosition = inertialToEarthFixed.transformPosition(inertialPosition);
            var point = path.get(index);

            assertEquals(expectedPosition.getX(), point.x(), 0.01);
            assertEquals(expectedPosition.getY(), point.y(), 0.01);
            assertEquals(expectedPosition.getZ(), point.z(), 0.01);
        }
        
        var currentInertialPosition = service.getPropagator(1L).propagate(currentDate).getPosition(inertialFrame);
        var currentEarthFixedPosition = inertialToEarthFixed.transformPosition(currentInertialPosition);
        
        assertEquals(currentEarthFixedPosition.getX(), path.get(0).x(), 0.01);
        assertEquals(currentEarthFixedPosition.getY(), path.get(0).y(), 0.01);
        assertEquals(currentEarthFixedPosition.getZ(), path.get(0).z(), 0.01);
        assertTrue(path.stream().allMatch(point -> Double.isFinite(point.x())
                && Double.isFinite(point.y()) && Double.isFinite(point.z())));
        assertEquals(path.get(0).x(), path.get(path.size() - 1).x(), 0.01);
        assertEquals(path.get(0).y(), path.get(path.size() - 1).y(), 0.01);
        assertEquals(path.get(0).z(), path.get(path.size() - 1).z(), 0.01);

        service.removeSatellite(1L);
        assertTrue(service.getOrbitPath(1L).isEmpty());
    }

    @Test
    void initializationRejectsEllipticalOrbitThatIntersectsEarth() {
        // Initialize the satellie with a highly elliptical orbit that intersects the Earth.
        Satellite satellite = new Satellite();
        satellite.setId(1L);
        satellite.setSemiMajorAxis(6_878_137.0);
        satellite.setEccentricity(0.7);
        satellite.setInclination(63.4);
        satellite.setArgumentOfPerigee(270.0);
        satellite.setRaan(45.0);
        satellite.setMeanAnomaly(0.0);

        var service = new OrbitalSimulationService(mock(SatelliteRepository.class));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> service.initializeSatellite(satellite));

        assertTrue(error.getMessage().contains("Orbit perigee must be above Earth's equatorial radius"));
    }

    @Test
    void orbitPathRefreshesFromTheCurrentSimulationDate() {
        // Initialize the satellie with a highly elliptical orbit.
        SatelliteRepository repository = mock(SatelliteRepository.class);
        Satellite satellite = new Satellite();
        satellite.setId(1L);
        satellite.setSemiMajorAxis(26_378_137.0);
        satellite.setEccentricity(0.7);
        satellite.setInclination(63.4);
        satellite.setArgumentOfPerigee(270.0);
        satellite.setRaan(45.0);
        satellite.setMeanAnomaly(0.0);
        when(repository.findById(1L)).thenReturn(Optional.of(satellite));
        when(repository.save(any(Satellite.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var service = new OrbitalSimulationService(repository);
        service.initializeSatellite(satellite);
        var initialPath = service.getOrbitPath(1L);

        service.propagateSatellite(1L, 1.0);

        var refreshedPath = service.getOrbitPath(1L);
        AbsoluteDate currentDate = service.getCurrentSimulationDate(1L);
        Frame inertialFrame = FramesFactory.getEME2000();
        Frame earthFrame = FramesFactory.getITRF(IERSConventions.IERS_2010, true);
        var currentInertialPosition = service.getPropagator(1L).propagate(currentDate).getPosition(inertialFrame);
        var expectedPosition = inertialFrame.getTransformTo(earthFrame, currentDate).transformPosition(currentInertialPosition);

        assertNotSame(initialPath, refreshedPath);
        assertEquals(expectedPosition.getX(), refreshedPath.get(0).x(), 0.01);
        assertEquals(expectedPosition.getY(), refreshedPath.get(0).y(), 0.01);
        assertEquals(expectedPosition.getZ(), refreshedPath.get(0).z(), 0.01);
    }
}
