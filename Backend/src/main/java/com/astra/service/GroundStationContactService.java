package com.astra.service;

import com.astra.dto.CommunicationSimulationModels.ActiveCommunication;
import com.astra.dto.CommunicationSimulationModels.ContactWindow;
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

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class GroundStationContactService {

    private final Map<Long, Map<Long, ActiveCommunication>> activeContacts = new ConcurrentHashMap<>();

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
}