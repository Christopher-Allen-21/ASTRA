package com.astra.service;

import com.astra.config.OrekitConfig;
import com.astra.model.ContactWindow;
import com.astra.model.GroundStation;
import com.astra.model.OrbitPathType;
import com.astra.model.Satellite;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.SatelliteRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.orekit.propagation.analytical.KeplerianPropagator;
import org.orekit.time.TimeScalesFactory;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class PassPredictionServiceTest {

    @BeforeAll
    static void loadOrekit() {
        new OrekitConfig().initializeOrekit();
    }

    @Test
    @SuppressWarnings("unchecked")
    void passAlreadyInProgressWhenPredictionStartsIsRecorded() {
        GroundStation kennedy = new GroundStation();
        kennedy.setName("Kennedy Space Center");
        kennedy.setLatitude(28.5729);
        kennedy.setLongitude(-80.6490);
        kennedy.setAltitude(0.0);

        // A freshly launched satellite starts directly above its launch site
        Satellite satellite = new Satellite();
        satellite.setId(1L);
        satellite.setOrbitPathType(OrbitPathType.EQUATORIAL);
        satellite.setSemiMajorAxis(6_878_137.0);
        satellite.setEccentricity(0.0);
        satellite.setInclination(0.0);
        satellite.setArgumentOfPerigee(0.0);
        OrbitalSimulationService orbit = new OrbitalSimulationService(mock(SatelliteRepository.class));
        orbit.placeAboveLaunchSite(satellite, kennedy);
        orbit.initializeSatellite(satellite);
        var initialOrbit = orbit.getPropagator(1L).getInitialState().getOrbit();

        ContactWindowRepository repository = mock(ContactWindowRepository.class);
        new PassPredictionService(repository, orbit)
                .calculateAndSavePasses(new KeplerianPropagator(initialOrbit), satellite, kennedy, 24);

        ArgumentCaptor<List<ContactWindow>> windows = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(windows.capture());
        ContactWindow firstPass = windows.getValue().get(0);
        var launch = initialOrbit.getDate().toDate(TimeScalesFactory.getUTC()).toInstant();
        assertAll(
                () -> assertEquals(launch.toEpochMilli(), firstPass.getAosTime().toEpochMilli(), 1),
                () -> assertTrue(Duration.between(firstPass.getAosTime(), firstPass.getLosTime()).toMinutes() >= 5,
                        "satellite overhead should stay in contact for several minutes"));
    }
}
