package com.astra.service;

import com.astra.model.ContactWindow;
import com.astra.model.GroundStation;
import com.astra.model.Satellite;
import com.astra.repository.ContactWindowRepository;
import com.astra.dto.ContactStatusDTO;

import lombok.RequiredArgsConstructor;

import org.hipparchus.util.FastMath;
import org.hipparchus.ode.events.Action;

import org.orekit.propagation.events.EventDetector;
import org.orekit.bodies.BodyShape;
import org.orekit.bodies.GeodeticPoint;
import org.orekit.bodies.OneAxisEllipsoid;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.TopocentricFrame;
import org.orekit.propagation.Propagator;
import org.orekit.propagation.SpacecraftState;
import org.orekit.propagation.events.ElevationDetector;
import org.orekit.propagation.events.EventDetector;
import org.orekit.propagation.events.handlers.EventHandler;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.TimeScalesFactory;
import org.orekit.utils.Constants;
import org.orekit.utils.IERSConventions;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PassPredictionService {

    private final ContactWindowRepository contactWindowRepository;
    private final OrbitalSimulationService orbitalSimulationService;
    
    // Ground stations can command a satellite whenever it is above their horizon
    private static final double MIN_ELEVATION_DEGREES = 0.0;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deleteWindowsForSession(UUID sessionId) {
        contactWindowRepository.deleteBySimulationSessionId(sessionId);
    }

    /**
     * Calculates and saves future contact windows.
     * @param propagator A pre-configured Propagator for the specific satellite
     * @param satellite The Satellite entity
     * @param groundStation The GroundStation entity
     * @param durationHours How far into the future to predict
     */
    // REQUIRES_NEW because predictions are refreshed after a data change commits, when joining that transaction would never save
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void calculateAndSavePasses(Propagator propagator, Satellite satellite, GroundStation groundStation, int durationHours) {
        
        // Create Earth using WGS84 standard
        Frame earthFrame = FramesFactory.getITRF(IERSConventions.IERS_2010, true);
        BodyShape earth = new OneAxisEllipsoid(
                Constants.WGS84_EARTH_EQUATORIAL_RADIUS,
                Constants.WGS84_EARTH_FLATTENING,
                earthFrame
        );

        // Create the Topocentric Frame representing your Ground Station
        GeodeticPoint stationPoint = new GeodeticPoint(
                FastMath.toRadians(groundStation.getLatitude()), 
                FastMath.toRadians(groundStation.getLongitude()), 
                groundStation.getAltitude()
        );
        TopocentricFrame stationFrame = new TopocentricFrame(earth, stationPoint, groundStation.getName());

        // Set up the event handler to find AOS and LOS
        PassHandler passHandler = new PassHandler(satellite, groundStation, stationFrame);

        // Configure the Elevation Detector
        ElevationDetector elevationDetector = new ElevationDetector(stationFrame)
                .withConstantElevation(FastMath.toRadians(MIN_ELEVATION_DEGREES))
                .withMaxCheck(60.0)  // Check roughly every 60 seconds
                .withThreshold(0.001) // 1 millisecond precision for the actual crossing
                .withHandler(passHandler);

        // Attach the detector and run the propagation
        propagator.addEventDetector(elevationDetector);
        
        SpacecraftState initialState = propagator.getInitialState();
        AbsoluteDate startDate = initialState.getDate();
        AbsoluteDate endDate = startDate.shiftedBy(durationHours * 3600.0);

        // The detector only reports horizon crossings, so a pass already underway (e.g. a satellite that just
        // launched from this station) has no AOS event and must be opened here
        double initialElevation = stationFrame.getElevation(initialState.getPosition(), initialState.getFrame(), startDate);
        if (initialElevation > FastMath.toRadians(MIN_ELEVATION_DEGREES)) {
            passHandler.openPass(startDate);
        }

        // Begin moving forward in time to simulate the satellite pass
        propagator.propagate(endDate);
        passHandler.closePass(endDate); // keep a pass still in progress when the prediction ends

        // Save all generated windows to the database
        contactWindowRepository.saveAll(passHandler.getGeneratedWindows());
    }

    /**
     * Function to delete all past contact windows from the database in order to save space
     */
    @Transactional
    public void deletePastWindows() {
        contactWindowRepository.deleteByLosTimeBefore(Instant.now());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deleteAllWindows() {
        contactWindowRepository.deleteAllInBatch();
    }

    public boolean isSatelliteVisible(Long satelliteId, Long groundStationId, Instant timeToCheck) {
        return contactWindowRepository
                .findCurrentContactWindow(satelliteId, groundStationId, timeToCheck)
                .isPresent();
    }

    public ContactStatusDTO getContactStatus(Long satelliteId, Long groundStationId) {
        Instant now = orbitalSimulationService.getSimulationInstant(satelliteId);

        Optional<ContactWindow> currentWindow = contactWindowRepository.findCurrentContactWindow(satelliteId, groundStationId, now);

        // Check if satellite is currently visible
        if (currentWindow.isPresent()) {
            return ContactStatusDTO.builder()
                    .simulationTime(now)
                    .satelliteId(satelliteId)
                    .groundStationId(groundStationId)
                    .currentlyVisible(true)
                    .nextAos(currentWindow.get().getAosTime())
                    .nextLos(currentWindow.get().getLosTime())
                    .build();
        }

        List<ContactWindow> upcomingWindows = contactWindowRepository.findUpcomingWindows(satelliteId, groundStationId, now);

        // If the satellite is not currently visible, get the next upcoming contact window (if any)
        if (!upcomingWindows.isEmpty()) {
            ContactWindow nextWindow = upcomingWindows.get(0);
            return ContactStatusDTO.builder()
                    .simulationTime(now)
                    .satelliteId(satelliteId)
                    .groundStationId(groundStationId)
                    .currentlyVisible(false)
                    .nextAos(nextWindow.getAosTime())
                    .nextLos(nextWindow.getLosTime())
                    .build();
        }

        // If there are no current or upcoming windows, return a default status
        return ContactStatusDTO.builder()
                .simulationTime(now)
                .satelliteId(satelliteId)
                .groundStationId(groundStationId)
                .currentlyVisible(false)
                .nextAos(null)
                .nextLos(null)
                .build();
    }

    /**
     * Custom EventHandler that pairs rising (AOS) and setting (LOS) events 
     * to build ContactWindow objects.
     */
    private static class PassHandler implements EventHandler {

        private final Satellite satellite;
        private final GroundStation groundStation;
        private final TopocentricFrame stationFrame;
        private final List<ContactWindow> generatedWindows = new ArrayList<>();
        
        private AbsoluteDate aosDate = null;
        private double maxElevationFound = 0.0;

        public PassHandler(Satellite satellite, GroundStation groundStation, TopocentricFrame stationFrame) {
            this.satellite = satellite;
            this.groundStation = groundStation;
            this.stationFrame = stationFrame;
        }

        @Override
        public Action eventOccurred(SpacecraftState s, EventDetector detector, boolean increasing) {
            if (increasing) {
                // Satellite is rising above the minimum elevation threshold (AOS)
                openPass(s.getDate());
            } else {
                // Satellite is setting below the threshold (LOS)
                closePass(s.getDate());
            }
            // Continue the simulation after processing the event
            return Action.CONTINUE;
        }

        void openPass(AbsoluteDate date) {
            aosDate = date;
            maxElevationFound = 0.0;
        }

        void closePass(AbsoluteDate losDate) {
            if (aosDate == null) {
                return;
            }
            ContactWindow window = ContactWindow.builder()
                    .satellite(satellite)
                    .groundStation(groundStation)
                    .aosTime(toInstant(aosDate))
                    .losTime(toInstant(losDate))
                    .maxElevation(org.hipparchus.util.FastMath.toDegrees(maxElevationFound))
                    .build();

            generatedWindows.add(window);
            aosDate = null; // Reset for the next pass
        }
        
        @Override
        public SpacecraftState resetState(EventDetector detector, SpacecraftState oldState) {
            return oldState;
        }

        public List<ContactWindow> getGeneratedWindows() {
            return generatedWindows;
        }

        private Instant toInstant(AbsoluteDate absoluteDate) {
            return Instant.ofEpochMilli(
                absoluteDate.toDate(TimeScalesFactory.getUTC()).getTime()
            );
        }
    }
}