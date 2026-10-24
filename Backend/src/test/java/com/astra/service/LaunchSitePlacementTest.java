package com.astra.service;

import com.astra.config.OrekitConfig;
import com.astra.model.GroundStation;
import com.astra.model.OrbitPathType;
import com.astra.model.Satellite;
import com.astra.repository.SatelliteRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LaunchSitePlacementTest {
    private static final GroundStation JOHNSON = groundStation("Johnson Space Center", 29.5593, -95.0900);
    private static final GroundStation GUIANA = groundStation("Guiana Space Centre", 5.2390, -52.7684);
    private static final GroundStation MAHIA = groundStation("Rocket Lab Launch Complex 1", -39.2615, 177.8649);

    // Geodetic and geocentric latitude differ by up to ~0.19 degrees
    private static final double POSITION_TOLERANCE_DEGREES = 0.25;

    private final SatelliteRepository repository = mock(SatelliteRepository.class);
    private final OrbitalSimulationService service = new OrbitalSimulationService(repository);

    @BeforeAll
    static void loadOrekit() {
        new OrekitConfig().initializeOrekit();
    }

    @Test
    void inclinedOrbitStartsAboveLaunchSiteHeadingNorth() {
        Satellite satellite = satellite(OrbitPathType.INCLINED, 6_878_137.0, 0.0, 45.0, 0.0);

        launch(satellite, JOHNSON);

        assertAbove(JOHNSON, satellite);
        assertEquals(45.0, satellite.getInclination());
        double startLatitude = satellite.getLatitude();
        when(repository.findById(1L)).thenReturn(Optional.of(satellite));
        service.propagateSatellite(1L, 60);
        assertTrue(satellite.getLatitude() > startLatitude, "satellite should start on the northbound pass");
    }

    @Test
    void ellipticalAndRetrogradeOrbitsStartAboveLaunchSite() {
        Satellite elliptical = satellite(OrbitPathType.HIGHLY_ELLIPTICAL, 26_600_000.0, 0.7, 63.4, 270.0);
        Satellite retrograde = satellite(OrbitPathType.SUN_SYNCHRONOUS, 6_878_137.0, 0.0, 98.6, 0.0);
        Satellite southern = satellite(OrbitPathType.POLAR, 6_878_137.0, 0.0, 90.0, 0.0);

        launch(elliptical, JOHNSON);
        launch(retrograde, GUIANA);
        launch(southern, MAHIA);

        assertAll(
                () -> assertAbove(JOHNSON, elliptical),
                () -> assertAbove(GUIANA, retrograde),
                () -> assertAbove(MAHIA, southern),
                () -> assertTrue(elliptical.getMeanAnomaly() >= 0.0 && elliptical.getMeanAnomaly() < 360.0),
                () -> assertTrue(retrograde.getRaan() >= 0.0 && retrograde.getRaan() < 360.0));
    }

    @Test
    void standardOrbitTooShallowForLaunchLatitudeIsRaisedToIt() {
        Satellite equatorial = satellite(OrbitPathType.EQUATORIAL, 6_878_137.0, 0.0, 0.0, 0.0);

        launch(equatorial, JOHNSON);

        assertAbove(JOHNSON, equatorial);
        assertEquals(29.5, equatorial.getInclination(), 0.2);
    }

    @Test
    void customInclinationThatCannotReachLaunchSiteIsRejected() {
        Satellite custom = satellite(OrbitPathType.CUSTOM, 6_878_137.0, 0.0, 10.0, 0.0);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.placeAboveLaunchSite(custom, JOHNSON));

        assertTrue(exception.getMessage().contains("cannot pass over Johnson Space Center"));
    }

    private void launch(Satellite satellite, GroundStation site) {
        service.placeAboveLaunchSite(satellite, site);
        service.initializeSatellite(satellite);
    }

    private static Satellite satellite(OrbitPathType pathType, double semiMajorAxis, double eccentricity,
            double inclination, double argumentOfPerigee) {
        Satellite satellite = new Satellite();
        satellite.setId(1L);
        satellite.setOrbitPathType(pathType);
        satellite.setSemiMajorAxis(semiMajorAxis);
        satellite.setEccentricity(eccentricity);
        satellite.setInclination(inclination);
        satellite.setArgumentOfPerigee(argumentOfPerigee);
        return satellite;
    }

    private static GroundStation groundStation(String name, double latitude, double longitude) {
        GroundStation groundStation = new GroundStation();
        groundStation.setName(name);
        groundStation.setLatitude(latitude);
        groundStation.setLongitude(longitude);
        groundStation.setAltitude(0.0);
        return groundStation;
    }

    private static void assertAbove(GroundStation site, Satellite satellite) {
        assertEquals(site.getLatitude(), satellite.getLatitude(), POSITION_TOLERANCE_DEGREES);
        assertEquals(site.getLongitude(), satellite.getLongitude(), POSITION_TOLERANCE_DEGREES);
    }
}
