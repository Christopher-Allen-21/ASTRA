package com.astra.service;

import com.astra.model.GroundStation;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.GroundStationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GroundStationServiceTest {
    private final GroundStationRepository repository = mock(GroundStationRepository.class);
    private final ContactWindowRepository contactWindows = mock(ContactWindowRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final GroundStationService service = new GroundStationService(repository, contactWindows, eventPublisher);

    @Test
    void creatingGroundStationRequestsPredictionRefresh() {
        GroundStation station = new GroundStation();
        when(repository.save(station)).thenReturn(station);

        assertSame(station, service.createGroundStation(station));

        verify(eventPublisher).publishEvent(any(PassPredictionRefreshRequested.class));
    }

    @Test
    void deletingGroundStationRemovesContactWindowsBeforeStationAndRequestsRefresh() {
        when(repository.existsById(4L)).thenReturn(true);

        assertTrue(service.deleteGroundStation(4L));

        var order = inOrder(contactWindows, repository, eventPublisher);
        order.verify(contactWindows).deleteByGroundStationId(4L);
        order.verify(repository).deleteById(4L);
        order.verify(eventPublisher).publishEvent(any(PassPredictionRefreshRequested.class));
    }

    @Test
    void missingGroundStationDoesNotDeleteOrRequestRefresh() {
        when(repository.existsById(4L)).thenReturn(false);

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
}