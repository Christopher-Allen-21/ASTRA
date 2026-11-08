package com.astra.service;

import com.astra.config.OrekitConfig;
import com.astra.model.Satellite;
import com.astra.model.PowerSource;
import com.astra.repository.SatelliteRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.propagation.SpacecraftState;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.IERSConventions;
import org.hipparchus.geometry.euclidean.threed.Vector3D;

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
    void activePowerSourceDepletesAndAutomaticallyFallsBackAtZero() {
        SatelliteRepository repository = mock(SatelliteRepository.class);
        Satellite satellite = satellite(31L, false);
        satellite.setBatteryLevel(0.005);
        satellite.setFuelLevel(50.0);
        when(repository.findById(31L)).thenReturn(Optional.of(satellite));
        when(repository.save(any(Satellite.class))).thenAnswer(invocation -> invocation.getArgument(0));
        OrbitalSimulationService service = new OrbitalSimulationService(repository);

        service.initializeSatellite(satellite);
        service.propagateSatellite(31L, 1.0);
        assertAll(
                () -> assertEquals(0.0, satellite.getBatteryLevel()),
                () -> assertEquals(PowerSource.FUEL, satellite.getActivePowerSource()));

        service.propagateSatellite(31L, 100.0);
        assertEquals(49.0, satellite.getFuelLevel(), 1e-9);

        satellite.setBatteryLevel(30.0);
        satellite.setFuelLevel(0.005);
        service.propagateSatellite(31L, 1.0);
        assertAll(
                () -> assertEquals(0.0, satellite.getFuelLevel()),
                () -> assertEquals(PowerSource.BATTERY, satellite.getActivePowerSource()));
    }

    @Test
    void deployedPanelsChangeTheForceDrivenTrajectory() {
        SatelliteRepository repository = mock(SatelliteRepository.class);
        Satellite stowedSatellite = satellite(11L, false);
        Satellite deployedSatellite = satellite(12L, false);
        when(repository.findById(11L)).thenReturn(Optional.of(stowedSatellite));
        when(repository.findById(12L)).thenReturn(Optional.of(deployedSatellite));
        when(repository.save(any(Satellite.class))).thenAnswer(invocation -> invocation.getArgument(0));
        OrbitalSimulationService service = new OrbitalSimulationService(repository);

        service.initializeSatellite(stowedSatellite);
        service.initializeSatellite(deployedSatellite);
        deployedSatellite.setSolarPanelsDeployed(true);
        service.reconfigureSolarPanels(deployedSatellite);

        service.propagateSatellite(stowedSatellite.getId(), 3600.0);
        service.propagateSatellite(deployedSatellite.getId(), 3600.0);

        AbsoluteDate stowedDate = service.getCurrentSimulationDate(stowedSatellite.getId());
        AbsoluteDate deployedDate = service.getCurrentSimulationDate(deployedSatellite.getId());
        Vector3D stowedPosition = service.getPropagator(stowedSatellite.getId())
                .propagate(stowedDate).getPosition(FramesFactory.getEME2000());
        Vector3D deployedPosition = service.getPropagator(deployedSatellite.getId())
                .propagate(deployedDate).getPosition(FramesFactory.getEME2000());

        assertTrue(Vector3D.distance(stowedPosition, deployedPosition) > 0.1,
                "deployed panel area should affect the propagated trajectory");
    }

    @Test
    void releasingPayloadReducesMassAppliesRecoilAndPersistsTheNewOrbit() {
        SatelliteRepository repository = mock(SatelliteRepository.class);
        Satellite satellite = satellite(21L, false);
        when(repository.findById(21L)).thenReturn(Optional.of(satellite));
        when(repository.save(any(Satellite.class))).thenAnswer(invocation -> invocation.getArgument(0));
        OrbitalSimulationService service = new OrbitalSimulationService(repository);
        service.initializeSatellite(satellite);
        AbsoluteDate separationDate = service.getCurrentSimulationDate(satellite.getId());
        SpacecraftState beforeRelease = service.getPropagator(satellite.getId()).propagate(separationDate);

        service.releasePayload(satellite);

        SpacecraftState afterRelease = service.getPropagator(satellite.getId()).propagate(separationDate);
        assertAll(
                () -> assertTrue(satellite.getPayloadDeployed()),
                () -> assertEquals(50.0, satellite.getPayloadMass()),
                () -> assertEquals(450.0, satellite.getMass()),
                () -> assertEquals(0.01,
                        beforeRelease.getPVCoordinates().getVelocity().getNorm()
                                - afterRelease.getPVCoordinates().getVelocity().getNorm(),
                        1e-5));

        OrbitalSimulationService resumedService = new OrbitalSimulationService(repository);
        resumedService.initializeSatellite(satellite);
        Vector3D resumedPosition = resumedService.getPropagator(satellite.getId())
                .propagate(resumedService.getCurrentSimulationDate(satellite.getId()))
                .getPosition(FramesFactory.getEME2000());
        assertTrue(Vector3D.distance(afterRelease.getPosition(FramesFactory.getEME2000()), resumedPosition) < 1e-3);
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

    private static Satellite satellite(Long id, boolean panelsDeployed) {
        Satellite satellite = new Satellite();
        satellite.setId(id);
        satellite.setName("Test satellite");
        satellite.setMass(500.0);
        satellite.setPayloadMass(50.0);
        satellite.setSolarPanelsDeployed(panelsDeployed);
        satellite.setSemiMajorAxis(6_878_137.0);
        satellite.setEccentricity(0.001);
        satellite.setInclination(28.5);
        satellite.setArgumentOfPerigee(0.0);
        satellite.setRaan(45.0);
        satellite.setMeanAnomaly(0.0);
        satellite.setLastSimulationDateUtc("2026-01-01T00:00:00Z");
        return satellite;
    }
}
