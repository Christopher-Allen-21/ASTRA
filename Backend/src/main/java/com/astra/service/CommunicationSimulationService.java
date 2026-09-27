package com.astra.service;
import com.astra.dto.CommunicationSimulationModels.*;

import com.astra.model.GroundStation;
import com.astra.model.Satellite;

import jakarta.annotation.PostConstruct;
import org.apache.commons.math3.special.Erf;
import org.orekit.bodies.GeodeticPoint;
import org.orekit.bodies.OneAxisEllipsoid;
import org.orekit.data.DataContext;
import org.orekit.data.DataProvidersManager;
import org.orekit.data.DirectoryCrawler;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.TopocentricFrame;
import org.orekit.models.earth.ReferenceEllipsoid;
import org.orekit.propagation.SpacecraftState;
import org.orekit.propagation.analytical.tle.TLE;
import org.orekit.propagation.analytical.tle.TLEPropagator;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.TimeScalesFactory;
import org.orekit.utils.Constants;
import org.orekit.utils.IERSConventions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class CommunicationSimulationService {
    public static final double BOLTZMANN_CONSTANT = 1.380649e-23;

    private Frame earthFrame;
    private OneAxisEllipsoid earth;


    @PostConstruct
    public void init() {
        this.earthFrame = FramesFactory.getITRF(IERSConventions.IERS_2010, true);
        this.earth = ReferenceEllipsoid.getWgs84(earthFrame);
    }

    // Simulate the communication pass between a satellite and a ground station
    public List<TelemetryPoint> simulatePass(CommunicationSimulationRequest request) {
        // Request the link budget parameters and fallback to the default S-band parameters if not provided
        LinkBudgetDto rf = request.linkBudget() != null ? request.linkBudget() : LinkBudgetDto.defaultSband();
        GroundStation station = request.groundStation();

        // Initialize the ground station frame
        GeodeticPoint stationPoint = new GeodeticPoint(
            Math.toRadians(station.getLatitude()),
            Math.toRadians(station.getLongitude()),
            station.getAltitude()
        );
        TopocentricFrame stationFrame = new TopocentricFrame(earth, stationPoint, "GroundStation");

        // TLE (Two-Line Element) propagation
        TLE tle = new TLE(request.tleLine1(), request.tleLine2());
        TLEPropagator propagator = TLEPropagator.selectExtrapolator(tle);

        // Calculate the start and end dates for the simulation
        AbsoluteDate startDate = tle.getDate();
        AbsoluteDate endDate = startDate.shiftedBy(request.durationSeconds());
        Instant baseInstant = startDate.toDate(TimeScalesFactory.getUTC()).toInstant();

        List<TelemetryPoint> telemetrySeries = new ArrayList<>();

        for (AbsoluteDate currentDate = startDate; currentDate.compareTo(endDate) <= 0; currentDate = currentDate.shiftedBy(request.stepSeconds())) {
            SpacecraftState state = propagator.propagate(currentDate);
            var pvCoordinates = state.getPVCoordinates().getPosition();
            Frame stateFrame = state.getFrame();

            // Elevation in radians and degrees
            double elevationRad = stationFrame.getElevation(pvCoordinates, stateFrame, currentDate);
            double elevationDeg = Math.toDegrees(elevationRad);

            // Azimuth in radians and degrees
            double azimuthRad = stationFrame.getAzimuth(pvCoordinates, stateFrame, currentDate);
            double azimuthDeg = Math.toDegrees(azimuthRad);

            // Distance in meters from the ground station to the satellite
            double rangeMeters = stationFrame.getRange(pvCoordinates, stateFrame, currentDate);

            // Boolean to determine if the satellite is visible based on the minimum elevation angle
            boolean isVisible = elevationDeg >= rf.minElevationDeg();

            // Default values for RSSI, SNR, and PSR when the satellite is not visible
            double rssi = -120.0;
            double snr = -999.0;
            double psr = 0.0;

            if (isVisible) {
                //Link Budget calculations
                double fspl = calculateFSPL(rangeMeters, rf.frequencyHz());
                rssi = rf.txPowerDbm() + rf.txGainDbi() - fspl + rf.rxGainDbi() - rf.miscLossesDb();

                double noiseFloor = calculateNoiseFloor(rf.systemTempK(), rf.bandwidthHz());
                snr = rssi - noiseFloor;

                int packetBits = rf.packetSizeBytes() * 8;
                psr = calculatePSR(snr, packetBits);
            }

            long elapsedSeconds = (long) currentDate.durationFrom(startDate);
            Instant pointTime = baseInstant.plusSeconds(elapsedSeconds);

            telemetrySeries.add(new TelemetryPoint(
                    pointTime,
                    elapsedSeconds,
                    elevationDeg,
                    azimuthDeg,
                    rangeMeters / 1000.0, // Convert to kilometers
                    rssi,
                    snr,
                    psr * 100.0, // Convert to percentage
                    isVisible,
                    SpacecraftTemperature.celsius(state)
            ));
        }
        return telemetrySeries;
    }

    public List<ContactWindow> calculateUpcomingWindows(CommunicationSimulationRequest request) {
        List<TelemetryPoint> fullPass = simulatePass(request);
        List<ContactWindow> windows = new ArrayList<>();
        
        Instant windowStart = null;
        
        for (TelemetryPoint point : fullPass) {
            if (point.isVisible() && windowStart == null) {
                windowStart = point.timestamp(); // Satellite rose above mask
            } else if (!point.isVisible() && windowStart != null) {
                windows.add(new ContactWindow(
                    1L, // Retrieve actual satellite ID mapping
                    request.groundStation().getId(), 
                    windowStart, 
                    point.timestamp() // Satellite set below mask
                ));
                windowStart = null;
            }
        }
        
        // Close window if simulation ends while satellite is still visible
        if (windowStart != null) {
            windows.add(new ContactWindow(1L, request.groundStation().getId(), windowStart, fullPass.get(fullPass.size() - 1).timestamp()));
        }
        
        return windows;
    }

    // Calculate the Free Space Path Loss (FSPL) in dB
    private double calculateFSPL(double distanceMeters, double frequencyHz) {
        double c = Constants.SPEED_OF_LIGHT;
        return 20 * Math.log10(distanceMeters) + 20 * Math.log10(frequencyHz) + 20 * Math.log10(4 * Math.PI / c);
    }

    // Calculate the noise floor in dBm based on the system temperature and bandwidth
    private double calculateNoiseFloor(double tempK, double bandwidthHz) {
        double noisePowerWatts = BOLTZMANN_CONSTANT * tempK * bandwidthHz;
        return 10 * Math.log10(noisePowerWatts * 1000.0); // Convert to dBm
    }

    // Calculate the Packet Success Rate (PSR) based on the SNR and packet size
    private double calculatePSR(double snrDb, int packetSizeBits) {
        double snrLinear = Math.pow(10, snrDb / 10.0);
        double ber = 0.5 * Erf.erfc(Math.sqrt(snrLinear));

        ber = Math.max(0.0, Math.min(0.5, ber));

        return Math.pow(1.0 - ber, packetSizeBits);
    }
}
