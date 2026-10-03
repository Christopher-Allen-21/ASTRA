// package com.astra.service;

// import com.astra.config.OrekitConfig;
// import com.astra.model.GroundStation;
// import com.astra.model.Satellite;
// import com.astra.repository.SatelliteRepository;
// import org.junit.jupiter.api.BeforeAll;
// import org.junit.jupiter.api.Test;
// import static org.junit.jupiter.api.Assertions.*;
// import static org.mockito.Mockito.*;

// class GroundStationContactServiceTest {
//     @BeforeAll
//     static void loadOrekit() { new OrekitConfig().initializeOrekit(); }

//     @Test
//     void overheadSatelliteAcquiresContactAndLosesItBeyondHorizon() {
//         var service = new GroundStationContactService(mock(OrbitalSimulationService.class),
//                 mock(SatelliteRepository.class));
//         GroundStation station = new GroundStation();
//         station.setId(1L); station.setLatitude(0.0); station.setLongitude(0.0); station.setAltitude(0.0);
//         Satellite satellite = new Satellite();
//         satellite.setId(2L); satellite.setLatitude(0.0); satellite.setLongitude(0.0);
//         satellite.setAltitude(400_000.0);
//         assertTrue(service.getActiveCommunications(1L).isEmpty());
//         service.evaluateContact(station, satellite, 5.0);
//         var contacts = service.getActiveCommunications(1L);
//         assertEquals(1, contacts.size());
//         assertEquals(90.0, contacts.getFirst().elevationDeg(), 1e-8);
//         assertEquals(400.0, contacts.getFirst().distanceKm(), 1e-8);
//         assertEquals(2L, contacts.getFirst().satelliteId());
//         assertEquals(1L, contacts.getFirst().groundStationId());
//         service.evaluateContact(station, satellite, 5.0);
//         assertEquals(1, service.getActiveCommunications(1L).size());
//         satellite.setLongitude(180.0);
//         service.evaluateContact(station, satellite, 5.0);
//         assertTrue(service.getActiveCommunications(1L).isEmpty());
//         assertEquals(1, contacts.size(), "Previously returned snapshots remain stable");
//     }
// }
