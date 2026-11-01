package com.astra.service;

import com.astra.model.GroundStation;
import com.astra.model.OrbitPathType;
import com.astra.model.Satellite;
import com.astra.repository.SatelliteRepository;
import com.astra.dto.OrbitPathPoint;

import org.hipparchus.geometry.euclidean.threed.Vector3D;

import org.orekit.bodies.GeodeticPoint;
import org.orekit.bodies.OneAxisEllipsoid;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.propagation.SpacecraftState;
import org.orekit.propagation.analytical.KeplerianPropagator;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.TimeScalesFactory;
import org.orekit.utils.Constants;
import org.orekit.utils.IERSConventions;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class OrbitalSimulationService {
    private static final int MIN_ORBIT_PATH_SEGMENTS = 360;
    private static final int MAX_ORBIT_PATH_SEGMENTS = 720;
    static final double LAUNCH_ASCENT_SECONDS = 120.0; // simulation seconds from liftoff to orbit insertion

    private final SatelliteRepository satelliteRepository;

    private final Map<Long, KeplerianPropagator> propagators = new ConcurrentHashMap<>();

    private final Map<Long, AbsoluteDate> simulationDates = new ConcurrentHashMap<>();

    private final Map<Long, List<OrbitPathPoint>> orbitPaths = new ConcurrentHashMap<>();

    private final Map<Long, LaunchAscent> ascents = new ConcurrentHashMap<>();

    // Climb from the launch site to the orbit insertion point, which sits directly above the site
    private record LaunchAscent(double siteLatitude, double siteLongitude, double siteAltitude,
            double insertionLatitude, double insertionLongitude, double insertionAltitude,
            double orbitalVelocity, double elapsedSeconds) {

        LaunchAscent advancedBy(double seconds) {
            return new LaunchAscent(siteLatitude, siteLongitude, siteAltitude, insertionLatitude, insertionLongitude,
                    insertionAltitude, orbitalVelocity, elapsedSeconds + seconds);
        }

        boolean isComplete() {
            return elapsedSeconds >= LAUNCH_ASCENT_SECONDS;
        }
    }

    public OrbitalSimulationService(SatelliteRepository satelliteRepository) {
        this.satelliteRepository = satelliteRepository;
    }

    public void initializeSatellite(Satellite satellite) {

        validateOrbitalElements(satellite);

        Frame inertialFrame = FramesFactory.getEME2000();

        // Resume from the satellite's last saved simulation timestamp if it exists; otherwise use Instant.now()
        String epochUtc = (satellite.getLastSimulationDateUtc() != null && !satellite.getLastSimulationDateUtc().isBlank())
                ? satellite.getLastSimulationDateUtc()
                : Instant.now().toString();

        AbsoluteDate initialDate = new AbsoluteDate(
                epochUtc,
                TimeScalesFactory.getUTC());

        KeplerianOrbit initialOrbit = new KeplerianOrbit(
                satellite.getSemiMajorAxis(),
                satellite.getEccentricity(),
                Math.toRadians(satellite.getInclination()),
                Math.toRadians(satellite.getArgumentOfPerigee()),
                Math.toRadians(satellite.getRaan()),
                Math.toRadians(satellite.getMeanAnomaly()),
                PositionAngleType.MEAN,
                inertialFrame,
                initialDate,
                Constants.WGS84_EARTH_MU
        );

        System.out.println("Initialized orbit for satellite: " + satellite.getName() + " at epoch " + epochUtc);
        this.printSatelliteState(satellite, initialOrbit);

        KeplerianPropagator propagator = new KeplerianPropagator(initialOrbit);

        propagators.put(satellite.getId(), propagator);

        simulationDates.put(satellite.getId(), initialDate);

        updateSatelliteState(satellite, propagator, initialDate);
        orbitPaths.put(satellite.getId(), calculateOrbitPath(propagator, initialDate));
    }

    /**
     * Sets RAAN and mean anomaly so that, at the current simulation instant, the satellite is directly
     * above the ground station it launches from, on the ascending (northbound) part of its orbit.
     */
    public void placeAboveLaunchSite(Satellite satellite, GroundStation launchSite) {
        String epochUtc = (satellite.getLastSimulationDateUtc() != null && !satellite.getLastSimulationDateUtc().isBlank())
                ? satellite.getLastSimulationDateUtc()
                : Instant.now().toString();
        AbsoluteDate launchDate = new AbsoluteDate(epochUtc, TimeScalesFactory.getUTC());
        satellite.setLastSimulationDateUtc(epochUtc);

        Frame inertialFrame = FramesFactory.getEME2000();
        Frame earthFrame = FramesFactory.getITRF(IERSConventions.IERS_2010, true);
        OneAxisEllipsoid earth = new OneAxisEllipsoid(
                Constants.WGS84_EARTH_EQUATORIAL_RADIUS,
                Constants.WGS84_EARTH_FLATTENING,
                earthFrame);

        GeodeticPoint site = new GeodeticPoint(
                Math.toRadians(launchSite.getLatitude()),
                Math.toRadians(launchSite.getLongitude()),
                launchSite.getAltitude() == null ? 0.0 : launchSite.getAltitude());

        Vector3D siteDirection = earthFrame.getTransformTo(inertialFrame, launchDate)
                .transformPosition(earth.transform(site))
                .normalize();

        double declination = Math.asin(siteDirection.getZ()); // geocentric latitude in the inertial frame
        double rightAscension = Math.atan2(siteDirection.getY(), siteDirection.getX());

        double inclination = Math.toRadians(satellite.getInclination());
        if (Math.sin(inclination) < Math.abs(Math.sin(declination)) - 1e-12) {
            if (satellite.getOrbitPathType() == OrbitPathType.CUSTOM) {
                throw new IllegalArgumentException(String.format(
                        "inclination %.2f degrees cannot pass over %s at latitude %.2f degrees",
                        satellite.getInclination(), launchSite.getName(), launchSite.getLatitude()));
            }
            double minimumInclination = Math.abs(declination);
            inclination = inclination > Math.PI / 2 ? Math.PI - minimumInclination : minimumInclination;
            satellite.setInclination(Math.toDegrees(inclination));
        }

        double sinU = Math.max(-1.0, Math.min(1.0, Math.sin(declination) / Math.sin(inclination)));
        double argumentOfLatitude = Math.asin(sinU);
        double raan = rightAscension - Math.atan2(Math.cos(inclination) * sinU, Math.cos(argumentOfLatitude));
        double argumentOfPerigee = Math.toRadians(satellite.getArgumentOfPerigee());

        KeplerianOrbit orbit = new KeplerianOrbit(
                satellite.getSemiMajorAxis(),
                satellite.getEccentricity(),
                inclination,
                argumentOfPerigee,
                raan,
                argumentOfLatitude - argumentOfPerigee,
                PositionAngleType.TRUE,
                inertialFrame,
                launchDate,
                Constants.WGS84_EARTH_MU);

        satellite.setRaan(normalizeDegrees(Math.toDegrees(raan)));
        satellite.setMeanAnomaly(normalizeDegrees(Math.toDegrees(orbit.getMeanAnomaly())));
    }

    /**
     * Starts the satellite on its launch pad and has it climb straight up to its orbit insertion point.
     */
    public void beginLaunchAscent(Satellite satellite, GroundStation launchSite) {
        LaunchAscent ascent = new LaunchAscent(
                launchSite.getLatitude(),
                launchSite.getLongitude(),
                launchSite.getAltitude() == null ? 0.0 : launchSite.getAltitude(),
                satellite.getLatitude(),
                satellite.getLongitude(),
                satellite.getAltitude(),
                satellite.getVelocity(),
                0.0);
        ascents.put(satellite.getId(), ascent);
        applyAscent(satellite, ascent);
    }

    private void applyAscent(Satellite satellite, LaunchAscent ascent) {
        double progress = Math.min(1.0, ascent.elapsedSeconds() / LAUNCH_ASCENT_SECONDS);
        double climb = progress * progress * (3.0 - 2.0 * progress); // eases out of the pad and into orbit

        satellite.setLatitude(ascent.siteLatitude() + (ascent.insertionLatitude() - ascent.siteLatitude()) * climb);
        satellite.setLongitude(ascent.siteLongitude() + (ascent.insertionLongitude() - ascent.siteLongitude()) * climb);
        satellite.setAltitude(ascent.siteAltitude() + (ascent.insertionAltitude() - ascent.siteAltitude()) * climb);
        satellite.setVelocity(ascent.orbitalVelocity() * progress);
    }

    private static double normalizeDegrees(double degrees) {
        double normalized = degrees % 360.0;
        return normalized < 0 ? normalized + 360.0 : normalized;
    }

    public KeplerianPropagator getPropagator(Long satelliteId) {
        return propagators.get(satelliteId);
    }

    public AbsoluteDate getCurrentSimulationDate(Long satelliteId) {
        return simulationDates.get(satelliteId);
    }

    public Instant getSimulationInstant(Long satelliteId) {
        AbsoluteDate date = simulationDates.get(satelliteId);
        if (date != null) {
            return date.toDate(TimeScalesFactory.getUTC()).toInstant();
        }
        return satelliteRepository.findById(satelliteId)
                .map(Satellite::getLastSimulationDateUtc)
                .filter(utc -> utc != null && !utc.isBlank())
                .map(Instant::parse)
                .orElseGet(Instant::now);
    }

    /**
     * Evicts in-memory Orekit objects when a user's session is paused/hibernated to save RAM.
     * Note: We keep `ascents` if a satellite is mid-launch so its 120s climb isn't lost on quick reconnects,
     * and the latest orbital state + timestamp are already persisted on the Satellite entity in PostgreSQL.
     */
    public void evictPropagator(Long satelliteId) {
        propagators.remove(satelliteId);
        simulationDates.remove(satelliteId);
        orbitPaths.remove(satelliteId);
    }

    /**
     * Completely deletes all state for a satellite when the satellite itself is deleted.
     */
    public void removeSatellite(Long satelliteId) {
        propagators.remove(satelliteId);
        simulationDates.remove(satelliteId);
        orbitPaths.remove(satelliteId);
        ascents.remove(satelliteId);
    }

    public List<OrbitPathPoint> getOrbitPath(Long satelliteId) {
        return orbitPaths.getOrDefault(satelliteId, List.of());
    }

    private List<OrbitPathPoint> calculateOrbitPath(KeplerianPropagator propagator, AbsoluteDate currentDate) {
        KeplerianOrbit currentOrbit = new KeplerianOrbit(propagator.propagate(currentDate).getOrbit());
        Frame inertialFrame = FramesFactory.getEME2000();
        Frame earthFrame = FramesFactory.getITRF(IERSConventions.IERS_2010, true);
        var inertialToEarthFixed = inertialFrame.getTransformTo(earthFrame, currentDate);
        int segments = Math.min(MAX_ORBIT_PATH_SEGMENTS, MIN_ORBIT_PATH_SEGMENTS + (int) Math.ceil(MIN_ORBIT_PATH_SEGMENTS * currentOrbit.getE()));
        List<OrbitPathPoint> points = new ArrayList<>(segments + 1);

        for (int index = 0; index <= segments; index++) {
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
            Vector3D inertialPosition = sampleOrbit.getPosition(inertialFrame);
            Vector3D position = inertialToEarthFixed.transformPosition(inertialPosition);
            points.add(new OrbitPathPoint(position.getX(), position.getY(), position.getZ()));
        }

        return List.copyOf(points);
    }

    public Satellite propagateSatellite(Long satelliteId, double seconds) {

        Satellite satellite = satelliteRepository.findById(satelliteId)
                .orElseThrow(() -> new IllegalArgumentException("Satellite not found: " + satelliteId));

        KeplerianPropagator propagator = propagators.get(satelliteId);

        AbsoluteDate currentDate = simulationDates.get(satelliteId);

        if (propagator == null || currentDate == null) {

            initializeSatellite(satellite);

            propagator = propagators.get(satelliteId);

            currentDate = simulationDates.get(satelliteId);
        }

        LaunchAscent ascent = ascents.get(satelliteId);
        if (ascent != null) {
            LaunchAscent advanced = ascent.advancedBy(seconds);
            if (advanced.isComplete()) {
                ascents.remove(satelliteId);
                updateSatelliteState(satellite, propagator, currentDate); // orbit insertion above the launch site
            } else {
                ascents.put(satelliteId, advanced);
                applyAscent(satellite, advanced);
                satelliteRepository.save(satellite);
            }
            return satellite;
        }

        AbsoluteDate nextDate = currentDate.shiftedBy(seconds);

        updateSatelliteState(satellite, propagator, nextDate);

        simulationDates.put(satelliteId, nextDate);
        orbitPaths.put(satelliteId, calculateOrbitPath(propagator, nextDate));

        return satellite;
    }

    private void updateSatelliteState(Satellite satellite, KeplerianPropagator propagator, AbsoluteDate date) {

        SpacecraftState state = propagator.propagate(date);

        Vector3D velocity = state.getPVCoordinates().getVelocity();

        satellite.setVelocity(velocity.getNorm());

        // Persist the current Mean Anomaly and UTC simulation timestamp so paused sessions resume seamlessly
        KeplerianOrbit keplerianOrbit = new KeplerianOrbit(state.getOrbit());
        satellite.setMeanAnomaly(normalizeDegrees(Math.toDegrees(keplerianOrbit.getMeanAnomaly())));
        satellite.setLastSimulationDateUtc(date.toDate(TimeScalesFactory.getUTC()).toInstant().toString());

        updateGeodeticPosition(satellite, state, date);
        satellite.setTemperature(SpacecraftTemperature.celsius(state));

        satelliteRepository.save(satellite);
    }

    private void updateGeodeticPosition(Satellite satellite, SpacecraftState state, AbsoluteDate date) {

        Frame earthFrame = FramesFactory.getITRF(IERSConventions.IERS_2010, true);

        OneAxisEllipsoid earth = new OneAxisEllipsoid(Constants.WGS84_EARTH_EQUATORIAL_RADIUS, Constants.WGS84_EARTH_FLATTENING, earthFrame);

        Vector3D position = state.getPosition(earthFrame);

        GeodeticPoint point = earth.transform(position, earthFrame, date);

        satellite.setLatitude(Math.toDegrees(point.getLatitude()));

        satellite.setLongitude(Math.toDegrees(point.getLongitude()));

        satellite.setAltitude(point.getAltitude());
    }

    private void validateOrbitalElements(Satellite satellite) {

        if (satellite.getSemiMajorAxis() == null) {
            throw new IllegalArgumentException("semiMajorAxis is null");
        }

        if (satellite.getEccentricity() == null) {
            throw new IllegalArgumentException("eccentricity is null");
        }

        if (satellite.getInclination() == null) {
            throw new IllegalArgumentException("inclination is null");
        }

        if (satellite.getArgumentOfPerigee() == null) {
            throw new IllegalArgumentException("argumentOfPerigee is null");
        }

        if (satellite.getRaan() == null) {
            throw new IllegalArgumentException("raan is null");
        }

        if (satellite.getMeanAnomaly() == null) {
            throw new IllegalArgumentException("meanAnomaly is null");
        }

        double semiMajorAxis = satellite.getSemiMajorAxis();
        double eccentricity = satellite.getEccentricity();
        if (Double.isFinite(semiMajorAxis)
                && Double.isFinite(eccentricity)
                && eccentricity >= 0.0
                && eccentricity < 1.0
                && semiMajorAxis * (1.0 - eccentricity) <= Constants.WGS84_EARTH_EQUATORIAL_RADIUS) {
            throw new IllegalArgumentException("Orbit perigee must be above Earth's equatorial radius");
        }
    }

    private void printSatelliteState(Satellite satellite, KeplerianOrbit initialOrbit) {
        System.out.println("\n===== NEW SATELLITE ORBIT =====");
        System.out.println("Satellite: " + satellite.getName());
        System.out.println("ID: " + satellite.getId());
        System.out.println("Altitude Type: " + satellite.getOrbitAltitudeType());
        System.out.println("Path Type: " + satellite.getOrbitPathType());
        System.out.println("Semi-Major Axis: " + initialOrbit.getA() + " m");
        System.out.println("Eccentricity: " + initialOrbit.getE());
        System.out.println("Inclination: " + Math.toDegrees(initialOrbit.getI()) + "°");
        System.out.println("Argument of Perigee: " + Math.toDegrees(initialOrbit.getPerigeeArgument()) + "°");
        System.out.println("RAAN: " + Math.toDegrees(initialOrbit.getRightAscensionOfAscendingNode()) + "°");
        System.out.println("Mean Anomaly: " + Math.toDegrees(initialOrbit.getMeanAnomaly()) + "°");
        System.out.println("===============================");
    }
}