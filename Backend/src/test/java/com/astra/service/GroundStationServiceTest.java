package com.astra.service;

import com.astra.model.GroundStation;
import com.astra.model.SimulationMode;
import com.astra.model.SimulationSession;
import com.astra.model.SimulationStatus;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.GroundStationRepository;
import com.astra.repository.SatelliteRepository;
import com.astra.repository.ScenarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GroundStationServiceTest {
    private final GroundStationRepository repository = mock(GroundStationRepository.class);
    private final ContactWindowRepository contactWindows = mock(ContactWindowRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final SatelliteRepository satellites = mock(SatelliteRepository.class);
    private final ScenarioRepository scenarios = mock(ScenarioRepository.class);
    private final GroundStationService service = new GroundStationService(repository, contactWindows, eventPublisher, satellites, scenarios);

    @Test
    void freePlayGroundStationsExcludeScenarioSeededStations() {
        SimulationSession session = simulationSession(SimulationMode.FREE_PLAY);
        GroundStation sessionStation = new GroundStation();
        when(repository.findBySimulationSessionId(session.getId())).thenReturn(List.of(sessionStation));

        assertEquals(List.of(sessionStation), service.getGroundStationsForSimulationSession(session));

        verify(repository, never()).findBySimulationSessionIsNull();
    }

    @Test
    void scenarioGroundStationsIncludeScenarioSeededStations() {
        SimulationSession session = simulationSession(SimulationMode.SCENARIO);
        GroundStation sessionStation = new GroundStation();
        GroundStation scenarioStation = new GroundStation();
        when(repository.findBySimulationSessionId(session.getId())).thenReturn(List.of(sessionStation));
        when(repository.findBySimulationSessionIsNull()).thenReturn(List.of(scenarioStation));

        assertEquals(List.of(sessionStation, scenarioStation), service.getGroundStationsForSimulationSession(session));
    }

    @Test
    void creatingGroundStationRequestsPredictionRefresh() {
        GroundStation station = new GroundStation();
        station.setName("  Wallops  ");
        when(repository.save(station)).thenReturn(station);

        assertSame(station, service.createGroundStation(station));

        assertEquals("Wallops", station.getName());
        verify(eventPublisher).publishEvent(any(PassPredictionRefreshRequested.class));
    }

    @Test
    void creatingGroundStationWithExistingNameIsRejected() {
        GroundStation existing = new GroundStation();
        existing.setId(1L);
        existing.setName("Johnson Space Center");
        when(repository.findByNameIgnoreCase("johnson space center")).thenReturn(List.of(existing));
        GroundStation duplicate = new GroundStation();
        duplicate.setName(" johnson space center ");

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.createGroundStation(duplicate));

        assertEquals(409, exception.getStatusCode().value());
        assertEquals("A ground station named 'johnson space center' already exists", exception.getReason());
        verify(repository, never()).save(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void freePlayCanReuseNameUsedByScenarioSeededStation() {
        SimulationSession freePlay = simulationSession(SimulationMode.FREE_PLAY);
        GroundStation scenarioStation = new GroundStation();
        scenarioStation.setId(1L);
        scenarioStation.setName("Kennedy Space Center");
        when(repository.findByNameIgnoreCase("Kennedy Space Center")).thenReturn(List.of(scenarioStation));
        GroundStation freePlayStation = new GroundStation();
        freePlayStation.setName("Kennedy Space Center");
        when(repository.save(freePlayStation)).thenReturn(freePlayStation);

        assertSame(freePlayStation, service.createGroundStation(freePlayStation, freePlay));

        assertSame(freePlay, freePlayStation.getSimulationSession());
        verify(repository).save(freePlayStation);
    }

    @Test
    void sameFreePlaySessionCannotCreateDuplicateGroundStationName() {
        SimulationSession freePlay = simulationSession(SimulationMode.FREE_PLAY);
        GroundStation existing = new GroundStation();
        existing.setId(1L);
        existing.setName("Kennedy Space Center");
        existing.setSimulationSession(freePlay);
        when(repository.findByNameIgnoreCase("Kennedy Space Center")).thenReturn(List.of(existing));
        GroundStation duplicate = new GroundStation();
        duplicate.setName("Kennedy Space Center");

        assertThrows(ResponseStatusException.class, () -> service.createGroundStation(duplicate, freePlay));

        verify(repository, never()).save(any());
    }

    @Test
    void creatingGroundStationWithoutNameIsRejected() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.createGroundStation(new GroundStation()));

        assertEquals(400, exception.getStatusCode().value());
        verify(repository, never()).save(any());
    }

    @Test
    void renamingGroundStationToAnotherStationsNameIsRejectedButKeepingItsOwnNameIsAllowed() {
        GroundStation current = new GroundStation();
        current.setId(4L);
        current.setName("Wallops");
        GroundStation other = new GroundStation();
        other.setId(5L);
        other.setName("Johnson Space Center");
        when(repository.findById(4L)).thenReturn(Optional.of(current));
        when(repository.findByNameIgnoreCase("Johnson Space Center")).thenReturn(List.of(other));
        when(repository.findByNameIgnoreCase("WALLOPS")).thenReturn(List.of(current));
        when(repository.save(current)).thenReturn(current);
        GroundStation renameToTaken = new GroundStation();
        renameToTaken.setName("Johnson Space Center");
        GroundStation keepOwnName = new GroundStation();
        keepOwnName.setName("WALLOPS");

        assertThrows(ResponseStatusException.class, () -> service.updateGroundStation(4L, renameToTaken));
        assertEquals("WALLOPS", service.updateGroundStation(4L, keepOwnName).orElseThrow().getName());
    }

    @Test
    void deletingGroundStationRemovesContactWindowsBeforeStationAndRequestsRefresh() {
        when(repository.findById(4L)).thenReturn(Optional.of(new GroundStation()));

        assertTrue(service.deleteGroundStation(4L));

        var order = inOrder(contactWindows, repository, eventPublisher);
        order.verify(contactWindows).deleteByGroundStationId(4L);
        order.verify(repository).deleteById(4L);
        order.verify(eventPublisher).publishEvent(any(PassPredictionRefreshRequested.class));
    }

    @Test
    void groundStationUsedAsLaunchSiteCannotBeDeleted() {
        GroundStation kennedy = new GroundStation();
        kennedy.setName("Kennedy Space Center");
        when(repository.findById(4L)).thenReturn(Optional.of(kennedy));
        when(satellites.existsByLaunchSiteId(4L)).thenReturn(true);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.deleteGroundStation(4L));

        assertEquals(409, exception.getStatusCode().value());
        assertEquals("Ground station 'Kennedy Space Center' is the launch site of a satellite or scenario. Skipping deletion.",
                exception.getReason());
        verify(repository, never()).deleteById(anyLong());
        verifyNoInteractions(contactWindows, eventPublisher);
    }

    @Test
    void missingGroundStationDoesNotDeleteOrRequestRefresh() {
        when(repository.findById(4L)).thenReturn(Optional.empty());

        assertFalse(service.deleteGroundStation(4L));

        verifyNoInteractions(contactWindows, eventPublisher);
        verify(repository, never()).deleteById(anyLong());
    }

    @Test
    void updateDoesNotTriggerPredictionRefresh() {
        GroundStation current = new GroundStation();
        GroundStation changes = new GroundStation();
        changes.setName("Updated station");
        when(repository.findById(4L)).thenReturn(Optional.of(current));
        when(repository.save(current)).thenReturn(current);

        assertSame(current, service.updateGroundStation(4L, changes).orElseThrow());

        verifyNoInteractions(contactWindows, eventPublisher);
    }

    private static SimulationSession simulationSession(SimulationMode mode) {
        SimulationSession session = new SimulationSession(null, mode, SimulationStatus.ACTIVE);
        session.setId(UUID.randomUUID());
        return session;
    }
}