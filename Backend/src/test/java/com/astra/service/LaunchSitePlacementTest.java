package com.astra.service;

import com.astra.config.OrekitConfig;
import com.astra.config.ScenarioSeedData;
import com.astra.model.GroundStation;
import com.astra.model.OrbitPathType;
import com.astra.model.Satellite;
import com.astra.repository.SatelliteRepository;
import com.astra.service.scenario.ScenarioParameters;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.orekit.utils.IERSConventions;
import org.orekit.utils.Constants;
import org.orekit.frames.TopocentricFrame;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.Frame;
import org.orekit.bodies.OneAxisEllipsoid;
import org.orekit.bodies.GeodeticPoint;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.TimeScalesFactory;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LaunchSitePlacementTest {
    private static final GroundStation JOHNSON = groundStation("Johnson Space Center", 29.5593, -95.0900);
    private static final GroundStation GUIANA = groundStation("Guiana Space Centre", 5.2390, -52.7684);
    private static final GroundStation KENNEDY = groundStation("Kennedy Space Center", 28.5729, -80.6490);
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
        assertEquals(45.0, satellite.getInclination(), 1e-10);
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

        // The lowest inclination that reaches Johnson is its declination in the inertial frame at launch,
        // which drifts by a few tenths of a degree over the day because of precession since J2000
        assertAbove(JOHNSON, equatorial);
        assertEquals(inertialDeclinationDegrees(JOHNSON, equatorial.getLastSimulationDateUtc()),
                equatorial.getInclination(), 1e-6);
    }

    @Test
    void customInclinationThatCannotReachLaunchSiteIsRejected() {
        Satellite custom = satellite(OrbitPathType.CUSTOM, 6_878_137.0, 0.0, 10.0, 0.0);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.placeAboveLaunchSite(custom, JOHNSON));

        assertTrue(exception.getMessage().contains("cannot pass over Johnson Space Center"));
    }

    @Test
    void satelliteClimbsFromLaunchSiteThenEntersOrbitAboveIt() {
        Satellite satellite = satellite(OrbitPathType.INCLINED, 6_878_137.0, 0.0, 45.0, 0.0);
        launch(satellite, KENNEDY);
        double insertionAltitude = satellite.getAltitude();
        var launchDate = service.getCurrentSimulationDate(1L);
        when(repository.findById(1L)).thenReturn(Optional.of(satellite));

        service.beginLaunchAscent(satellite, KENNEDY);
        assertAll(
                () -> assertAbove(KENNEDY, satellite),
                () -> assertEquals(0.0, satellite.getAltitude()),
                () -> assertEquals(0.0, satellite.getVelocity()));

        service.propagateSatellite(1L, OrbitalSimulationService.LAUNCH_ASCENT_SECONDS / 2);
        assertAll(
                () -> assertAbove(KENNEDY, satellite),
                () -> assertEquals(insertionAltitude / 2, satellite.getAltitude(), 1.0),
                () -> assertEquals(launchDate, service.getCurrentSimulationDate(1L), "orbit clock holds during the climb"));

        service.propagateSatellite(1L, OrbitalSimulationService.LAUNCH_ASCENT_SECONDS / 2);
        assertAll(
                () -> assertAbove(KENNEDY, satellite),
                () -> assertEquals(insertionAltitude, satellite.getAltitude(), 1.0));

        double insertionLatitude = satellite.getLatitude();
        service.propagateSatellite(1L, 60);
        assertTrue(satellite.getLatitude() > insertionLatitude, "satellite should continue on its northbound pass");
    }

    @Test
    void equatorialLaunchFromKennedyCrossesAtlanticDropZoneWhileAboveKennedysHorizon() {
        Satellite satellite = satellite(OrbitPathType.EQUATORIAL, 6_878_137.0, 0.0, 0.0, 0.0);
        launch(satellite, KENNEDY);
        when(repository.findById(1L)).thenReturn(Optional.of(satellite));
        service.beginLaunchAscent(satellite, KENNEDY);
        service.propagateSatellite(1L, OrbitalSimulationService.LAUNCH_ASCENT_SECONDS);

        Frame earthFrame = FramesFactory.getITRF(IERSConventions.IERS_2010, true);
        OneAxisEllipsoid earth = new OneAxisEllipsoid(Constants.WGS84_EARTH_EQUATORIAL_RADIUS,
                Constants.WGS84_EARTH_FLATTENING, earthFrame);
        TopocentricFrame kennedy = new TopocentricFrame(earth, new GeodeticPoint(
                Math.toRadians(KENNEDY.getLatitude()), Math.toRadians(KENNEDY.getLongitude()), 0.0), "Kennedy");

        int secondsInZone = 0;
        for (int second = 0; second < 600; second += 5) {
            service.propagateSatellite(1L, 5);
            double distanceKm = ScenarioParameters.groundDistanceKm(
                    satellite.getLatitude(), satellite.getLongitude(), 26.6, -59.8);
            if (distanceKm <= 300.0) {
                secondsInZone += 5;
                var date = service.getCurrentSimulationDate(1L);
                var position = service.getPropagator(1L).propagate(date).getPosition(earthFrame);
                double elevation = Math.toDegrees(kennedy.getElevation(position, earthFrame, date));
                assertTrue(elevation > 0.0, "Kennedy should see the satellite in the drop zone, elevation " + elevation);
                assertTrue(satellite.getAltitude() > 450_000.0 && satellite.getAltitude() < 600_000.0);
            }
        }
        assertTrue(secondsInZone >= 60, "satellite should spend at least a minute in the drop zone but spent " + secondsInZone + " s");
    }

    @Test
    void equatorialLaunchFromJohnsonCrossesSolarCheckpointThenPayloadZoneWithinTimeLimit() {
        Satellite satellite = satellite(OrbitPathType.EQUATORIAL, 6_878_137.0, 0.0, 0.0, 0.0);
        launch(satellite, JOHNSON);
        when(repository.findById(1L)).thenReturn(Optional.of(satellite));
        service.beginLaunchAscent(satellite, JOHNSON);
        service.propagateSatellite(1L, OrbitalSimulationService.LAUNCH_ASCENT_SECONDS);

        Frame earthFrame = FramesFactory.getITRF(IERSConventions.IERS_2010, true);
        OneAxisEllipsoid earth = new OneAxisEllipsoid(Constants.WGS84_EARTH_EQUATORIAL_RADIUS,
                Constants.WGS84_EARTH_FLATTENING, earthFrame);
        TopocentricFrame johnson = new TopocentricFrame(earth, new GeodeticPoint(
                Math.toRadians(JOHNSON.getLatitude()), Math.toRadians(JOHNSON.getLongitude()), 0.0), "Johnson");

        // Mission clock already includes the ascent; the mission fails at 600 s
        int missionSeconds = (int) OrbitalSimulationService.LAUNCH_ASCENT_SECONDS;
        int firstSolar = -1, lastSolar = -1, firstPayload = -1, lastPayload = -1;
        for (; missionSeconds < 600; ) {
            service.propagateSatellite(1L, 5);
            missionSeconds += 5;
            boolean inSolar = ScenarioParameters.groundDistanceKm(satellite.getLatitude(), satellite.getLongitude(),
                    ScenarioSeedData.JOHNSON_SOLAR_LATITUDE, ScenarioSeedData.JOHNSON_SOLAR_LONGITUDE)
                    <= ScenarioSeedData.JOHNSON_SOLAR_RADIUS_KM;
            boolean inPayload = ScenarioParameters.groundDistanceKm(satellite.getLatitude(), satellite.getLongitude(),
                    ScenarioSeedData.JOHNSON_PAYLOAD_LATITUDE, ScenarioSeedData.JOHNSON_PAYLOAD_LONGITUDE)
                    <= ScenarioSeedData.JOHNSON_PAYLOAD_RADIUS_KM;
            if (!inSolar && !inPayload) {
                continue;
            }
            var date = service.getCurrentSimulationDate(1L);
            var position = service.getPropagator(1L).propagate(date).getPosition(earthFrame);
            double elevation = Math.toDegrees(johnson.getElevation(position, earthFrame, date));
            assertTrue(elevation > 0.0, "Johnson should see the satellite in the target zone, elevation " + elevation);
            assertTrue(satellite.getAltitude() > 450_000.0 && satellite.getAltitude() < 600_000.0);
            if (inSolar) {
                if (firstSolar < 0) firstSolar = missionSeconds;
                lastSolar = missionSeconds;
            }
            if (inPayload) {
                if (firstPayload < 0) firstPayload = missionSeconds;
                lastPayload = missionSeconds;
            }
        }

        String windows = "solar T+" + firstSolar + "-" + lastSolar + " s, payload T+" + firstPayload + "-" + lastPayload + " s";
        System.out.println("Johnson scenario zone windows: " + windows);
        assertTrue(firstSolar > 0 && lastSolar - firstSolar >= 60, "solar checkpoint window too short: " + windows);
        assertTrue(firstPayload > lastSolar, "payload zone should come after the solar checkpoint: " + windows);
        assertTrue(lastPayload - firstPayload >= 60, "payload window too short: " + windows);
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

    private static double inertialDeclinationDegrees(GroundStation station, String epochUtc) {
        Frame earthFrame = FramesFactory.getITRF(IERSConventions.IERS_2010, true);
        OneAxisEllipsoid earth = new OneAxisEllipsoid(Constants.WGS84_EARTH_EQUATORIAL_RADIUS,
                Constants.WGS84_EARTH_FLATTENING, earthFrame);
        GeodeticPoint site = new GeodeticPoint(Math.toRadians(station.getLatitude()),
                Math.toRadians(station.getLongitude()), 0.0);
        AbsoluteDate date = new AbsoluteDate(epochUtc, TimeScalesFactory.getUTC());
        double z = earthFrame.getTransformTo(FramesFactory.getEME2000(), date)
                .transformPosition(earth.transform(site)).normalize().getZ();
        return Math.toDegrees(Math.abs(Math.asin(z)));
    }
}
