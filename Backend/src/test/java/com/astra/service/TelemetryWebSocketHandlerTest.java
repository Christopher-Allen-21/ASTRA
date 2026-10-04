package com.astra.service;

import com.astra.dto.OrbitalTelemetry;
import com.astra.model.Satellite;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.*;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TelemetryWebSocketHandlerTest {
    private WebSocketSession session(String id) {
        var session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        when(session.isOpen()).thenReturn(true);
        return session;
    }

    @Test
    void broadcastsImmutableDynamicStateToAllClients() throws Exception {
        var mapper = JsonMapper.builder().build();
        var handler = new TelemetryWebSocketHandler(mapper);
        try {
            var first = session("first");
            var second = session("second");
            handler.afterConnectionEstablished(first);
            handler.afterConnectionEstablished(second);
            var satellite = new Satellite();
            satellite.setId(7L);
            satellite.setLatitude(42.0);
            satellite.setTemperature(18.5);
            var snapshot = OrbitalTelemetry.from(satellite);
            satellite.setLatitude(0.0);
            handler.publish(List.of(snapshot));
            var message = ArgumentCaptor.forClass(TextMessage.class);
            verify(first, timeout(2000)).sendMessage(message.capture());
            verify(second, timeout(2000)).sendMessage(any(TextMessage.class));
            var json = mapper.readTree(message.getValue().getPayload());
            assertEquals("orbital.telemetry", json.get("type").asText());
            assertNotNull(java.time.Instant.parse(json.get("timestamp").asText()));
            assertEquals(7L, json.get("satellites").get(0).get("id").asLong());
            assertEquals(42.0, json.get("satellites").get(0).get("latitude").asDouble());
            assertEquals(18.5, json.get("satellites").get(0).get("temperature").asDouble());
            assertFalse(json.get("satellites").get(0).has("semiMajorAxis"));
        } finally {
            handler.shutdown();
        }
    }

    @Test
    void failedAndClosedClientsDoNotReceiveSubsequentFrames() throws Exception {
        var handler = new TelemetryWebSocketHandler(JsonMapper.builder().build());
        try {
            var failed = session("failed");
            var closed = session("closed");
            var healthy = session("healthy");
            var failedClosed = new CountDownLatch(1);
            doThrow(new IOException("Disconnected")).when(failed).sendMessage(any());
            doAnswer(invocation -> { failedClosed.countDown(); return null; })
                    .when(failed).close(CloseStatus.SERVER_ERROR);
            handler.afterConnectionEstablished(failed);
            handler.afterConnectionEstablished(closed);
            handler.afterConnectionEstablished(healthy);
            handler.afterConnectionClosed(closed, CloseStatus.NORMAL);
            handler.publish(List.of());
            assertTrue(failedClosed.await(2, TimeUnit.SECONDS));
            verify(healthy, timeout(2000)).sendMessage(any());
            handler.publish(List.of());
            verify(healthy, timeout(2000).times(2)).sendMessage(any());
            verify(failed, times(1)).sendMessage(any());
            verify(closed, never()).sendMessage(any());
        } finally {
            handler.shutdown();
        }
    }
}
