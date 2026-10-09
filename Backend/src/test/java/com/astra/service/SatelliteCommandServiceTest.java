// package com.astra.service;

// import com.astra.model.Satellite;
// import com.astra.repository.SatelliteRepository;
// import org.junit.jupiter.api.Test;
// import java.util.Optional;
// import static org.junit.jupiter.api.Assertions.*;
// import static org.mockito.Mockito.*;

// class SatelliteCommandServiceTest {
//     private final SatelliteRepository repository = mock(SatelliteRepository.class);
//     private final SatelliteCommandService service = new SatelliteCommandService(repository);

//     @Test
//     void commandsPersistRequestedValuesAndPreserveIdentity() {
//         Satellite satellite = new Satellite();
//         satellite.setId(7L);
//         satellite.setName("ASTRA");
//         when(repository.findById(7L)).thenReturn(Optional.of(satellite));
//         when(repository.save(satellite)).thenReturn(satellite);
//         assertSame(satellite, service.changeAltitude(7L, 400_000.0).orElseThrow());
//         service.changeSpeed(7L, 7700.0);
//         service.changePosition(7L, -30.0, 120.0);
//         service.changeBatteryLevel(7L, 75.0);
//         service.changeTemperature(7L, -20.0);
//         service.deployPayload(7L);
//         assertAll(
//                 () -> assertEquals(400_000.0, satellite.getAltitude()),
//                 () -> assertEquals(7700.0, satellite.getVelocity()),
//                 () -> assertEquals(-30.0, satellite.getLatitude()),
//                 () -> assertEquals(120.0, satellite.getLongitude()),
//                 () -> assertEquals(75.0, satellite.getBatteryLevel()),
//                 () -> assertEquals(-20.0, satellite.getTemperature()),
//                 () -> assertTrue(satellite.getPayloadDeployed()),
//                 () -> assertEquals("ASTRA", satellite.getName()),
//                 () -> assertEquals(7L, satellite.getId()));
//         verify(repository, times(6)).save(satellite);
//     }

//     @Test
//     void panelsCanBeDeployedAndRetracted() {
//         Satellite satellite = new Satellite();
//         when(repository.findById(7L)).thenReturn(Optional.of(satellite));
//         when(repository.save(satellite)).thenReturn(satellite);
//         service.toggleSolarPanels(7L);
//         assertTrue(satellite.getSolarPanelsDeployed());
//         service.toggleSolarPanels(7L);
//         assertFalse(satellite.getSolarPanelsDeployed());
//         verify(repository, times(2)).save(satellite);
//     }

//     @Test
//     void missingSatelliteDoesNotWriteAnything() {
//         when(repository.findById(99L)).thenReturn(Optional.empty());
//         assertTrue(service.changeAltitude(99L, 1.0).isEmpty());
//         assertTrue(service.changeSpeed(99L, 1.0).isEmpty());
//         assertTrue(service.changePosition(99L, 1.0, 2.0).isEmpty());
//         assertTrue(service.changeBatteryLevel(99L, 1.0).isEmpty());
//         assertTrue(service.changeTemperature(99L, 1.0).isEmpty());
//         assertTrue(service.deployPayload(99L).isEmpty());
//         assertTrue(service.toggleSolarPanels(99L).isEmpty());
//         verify(repository, never()).save(any());
//     }
// }
