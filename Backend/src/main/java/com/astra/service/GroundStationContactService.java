package com.astra.service;

import com.astra.dto.CommunicationSimulationModels.ActiveCommunication;
import com.astra.dto.CommunicationSimulationModels.ContactWindow;
import com.astra.repository.SatelliteRepository;
import com.astra.service.OrbitalSimulationService;
import com.astra.model.GroundStation;
import com.astra.model.Satellite;

import org.orekit.bodies.GeodeticPoint;
import org.orekit.bodies.OneAxisEllipsoid;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.TopocentricFrame;
import org.orekit.models.earth.ReferenceEllipsoid;
import org.orekit.utils.IERSConventions;
import org.springframework.stereotype.Service;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.TimeScalesFactory;
import org.orekit.propagation.analytical.KeplerianPropagator;
import org.orekit.propagation.SpacecraftState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import java.time.Instant;

@Service
public class GroundStationContactService {

    private final Map<Long, Map<Long, ActiveCommunication>> activeContacts = new ConcurrentHashMap<>();

    private final OrbitalSimulationService orbitalSimulationService;
    private final SatelliteRepository satelliteRepository;

    public GroundStationContactService(OrbitalSimulationService orbitalSimulationService, SatelliteRepository satelliteRepository) {
        this.orbitalSimulationService = orbitalSimulationService;
        this.satelliteRepository = satelliteRepository;
    }

    public void evaluateContact(GroundStation station, Satellite satellite, double minElevationDeg) {
        Frame earthFrame = FramesFactory.getITRF(IERSConventions.IERS_2010, true);
        OneAxisEllipsoid earth = ReferenceEllipsoid.getWgs84(earthFrame);

        GeodeticPoint stationPoint = new GeodeticPoint(
            Math.toRadians(station.getLatitude()),
            Math.toRadians(station.getLongitude()),
            station.getAltitude()
        );

        TopocentricFrame stationFrame = new TopocentricFrame(earth, stationPoint, "Ground Station");

        GeodeticPoint satPoint = new GeodeticPoint(
            Math.toRadians(satellite.getLatitude()),
            Math.toRadians(satellite.getLongitude()),
            satellite.getAltitude()
        );

        double elevationRad = stationFrame.getElevation(
            earth.transform(satPoint), earthFrame, null
        );

        double elevationDeg = Math.toDegrees(elevationRad);

        activeContacts.putIfAbsent(station.getId(), new ConcurrentHashMap<>());

        if (elevationDeg >= minElevationDeg) {
            double rangeMeters = stationFrame.getRange(earth.transform(satPoint), earthFrame, null);
            activeContacts.get(station.getId()).put(satellite.getId(), new ActiveCommunication(satellite.getId(), station.getId(), elevationDeg, rangeMeters / 1000.0));
        } else {
            activeContacts.get(station.getId()).remove(satellite.getId());
        }

    }

    public List<ActiveCommunication> getActiveCommunications(Long stationId) {
        if (!activeContacts.containsKey(stationId)) {
            return List.of();
        }
        return List.copyOf(activeContacts.get(stationId).values());
    }

    public List<ContactWindow> getNextContactWindows(GroundStation station) {
        List <ContactWindow> windows = new ArrayList<>();
        List <Satellite> satellites = satelliteRepository.findAll();

        Frame earthFrame = FramesFactory.getITRF(IERSConventions.IERS_2010, true);
        OneAxisEllipsoid earth = ReferenceEllipsoid.getWgs84(earthFrame);
        GeodeticPoint stationPoint = new GeodeticPoint(
            Math.toRadians(station.getLatitude()),
            Math.toRadians(station.getLongitude()),
            station.getAltitude()
        );

        TopocentricFrame stationFrame = new TopocentricFrame(earth, stationPoint, "Ground Station");

        for (Satellite satellite : satellites) {
            KeplerianPropagator propagator = orbitalSimulationService.getPropagator(satellite.getId());
            AbsoluteDate currentDate = orbitalSimulationService.getCurrentSimulationDate(satellite.getId());

            if (propagator == null || currentDate == null) continue;

            double secondsFromEpoch = currentDate.durationFrom(AbsoluteDate.J2000_EPOCH);
            AbsoluteDate searchDate = currentDate.shiftedBy(-(secondsFromEpoch % 60));
            AbsoluteDate endDate = currentDate.shiftedBy(24 * 3600.0);

            double stepSeconds = 60.0;

            Instant windowStart = null;
            Instant windowEnd = null;

            while (searchDate.compareTo(endDate) <= 0) {
                SpacecraftState state = propagator.propagate(searchDate);

                double elevationRad = stationFrame.getElevation(
                    state.getPVCoordinates().getPosition(),
                    state.getFrame(),
                    searchDate
                );
                double elevationDeg = Math.toDegrees(elevationRad);

                if (elevationDeg >= 5.0) {
                    if (windowStart == null) {
                        AbsoluteDate refineStart = searchDate;
                        
                        while (true) {
                            refineStart = refineStart.shiftedBy(-1.0);
                            SpacecraftState refState = propagator.propagate(refineStart);

                            double refElevation = Math.toDegrees(stationFrame.getElevation(refState.getPVCoordinates().getPosition(), refState.getFrame(), refineStart));

                            if (refElevation < 5.0) {
                                windowStart = refineStart.shiftedBy(1.0).toDate(TimeScalesFactory.getUTC()).toInstant();
                                break;
                            }

                            if (refineStart.durationFrom(currentDate) < -3600) {
                                windowStart = refineStart.toDate(TimeScalesFactory.getUTC()).toInstant();
                                break;
                            }
                        }
                    }
                } else if (windowStart != null) {
                    AbsoluteDate refineEnd = searchDate;

                    while (true) {
                        refineEnd = refineEnd.shiftedBy(-1.0);
                        SpacecraftState refState = propagator.propagate(refineEnd);

                        double refElevation = Math.toDegrees(stationFrame.getElevation(refState.getPVCoordinates().getPosition(), refState.getFrame(), refineEnd));

                        if (refElevation >= 5.0) {
                            windowEnd = refineEnd.toDate(TimeScalesFactory.getUTC()).toInstant();
                            break;
                        }
                    }
                    break;
                }

                searchDate = searchDate.shiftedBy(stepSeconds);
            }

            if (windowStart != null) {
                if (windowEnd == null) windowEnd = endDate.toDate(TimeScalesFactory.getUTC()).toInstant();
                windows.add(new ContactWindow(satellite.getId(), station.getId(), windowStart, windowEnd));
            }
        }
        return windows;
    }
}