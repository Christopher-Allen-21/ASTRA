package com.astra.service;

import com.astra.dto.OrbitalTelemetry;
import com.astra.dto.OrbitPathPoint;
import com.astra.model.Satellite;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.*;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TelemetryWebSocketHandlerTest {
    private static final UUID SIMULATION_SESSION_ID =
            UUID.fromString("123e4567-e89b-12d3-a456-426614174000");

    private WebSocketSession session(String id) {
        var session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        when(session.isOpen()).thenReturn(true);
        when(session.getUri()).thenReturn(URI.create(
                "ws://localhost/ws/telemetry?sessionId=" + SIMULATION_SESSION_ID));
        when(session.getAttributes()).thenReturn(new HashMap<>());
        return session;
    }

    @Test
    void broadcastsImmutableFullSatelliteStateToAllClients() throws Exception {
        var mapper = JsonMapper.builder().build();
        var handler = new TelemetryWebSocketHandler(mapper, mock(SimulationScheduler.class));
        try {
            var first = session("first");
            var second = session("second");
            handler.afterConnectionEstablished(first);
            handler.afterConnectionEstablished(second);
            var satellite = new Satellite();
            satellite.setId(7L);
            satellite.setLatitude(42.0);
            satellite.setName("Test satellite");
            satellite.setMass(100.0);
            satellite.setSemiMajorAxis(6778137.0);
            satellite.setTemperature(18.5);
            var snapshot = OrbitalTelemetry.from(satellite, List.of(new OrbitPathPoint(1.0, 2.0, 3.0)));
            satellite.setLatitude(0.0);
            handler.publishToSession(SIMULATION_SESSION_ID, List.of(snapshot), 10);
            var message = ArgumentCaptor.forClass(TextMessage.class);
            
            verify(first, timeout(2000)).sendMessage(message.capture());
            verify(second, timeout(2000)).sendMessage(any(TextMessage.class));
            
            var json = mapper.readTree(message.getValue().getPayload());
            assertEquals("orbital.telemetry", json.get("type").asText());
            assertEquals(10, json.get("speedMultiplier").asInt());
            assertNotNull(java.time.Instant.parse(json.get("timestamp").asText()));
            assertEquals(7L, json.get("satellites").get(0).get("id").asLong());
            assertEquals(42.0, json.get("satellites").get(0).get("latitude").asDouble());
            assertEquals(18.5, json.get("satellites").get(0).get("temperature").asDouble());
            assertEquals(100.0, json.get("satellites").get(0).get("fuelLevel").asDouble());
            assertEquals("BATTERY", json.get("satellites").get(0).get("activePowerSource").asText());
            assertEquals("Test satellite", json.get("satellites").get(0).get("name").asText());
            assertEquals(100.0, json.get("satellites").get(0).get("mass").asDouble());
            assertEquals(6778137.0, json.get("satellites").get(0).get("semiMajorAxis").asDouble());
            assertTrue(json.get("satellites").get(0).get("orbitPath").isArray());
            assertEquals(1, json.get("satellites").get(0).get("orbitPath").size());
            assertEquals(1.0, json.get("satellites").get(0).get("orbitPath").get(0).get("x").asDouble());
            
            var fields = new java.util.HashSet<String>();
            json.get("satellites").get(0).propertyNames().forEach(fields::add);
            assertEquals(java.util.Set.of("id", "name", "mass", "orbitAltitudeType", "orbitPathType",
                    "semiMajorAxis", "eccentricity", "inclination", "argumentOfPerigee", "raan",
                    "meanAnomaly", "latitude", "longitude", "altitude", "velocity", "temperature",
                    "batteryLevel", "fuelLevel", "activePowerSource", "payloadDeployed",
                    "solarPanelsDeployed", "orbitPath"), fields);
        } finally {
            handler.shutdown();
        }
    }

    @Test
    void failedAndClosedClientsDoNotReceiveSubsequentFrames() throws Exception {
        var handler = new TelemetryWebSocketHandler(JsonMapper.builder().build(), mock(SimulationScheduler.class));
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
            handler.publishToSession(SIMULATION_SESSION_ID, List.of(), 1);
            
            assertTrue(failedClosed.await(2, TimeUnit.SECONDS));
            verify(healthy, timeout(2000)).sendMessage(any());
            handler.publishToSession(SIMULATION_SESSION_ID, List.of(), 1);
            
            verify(healthy, timeout(2000).times(2)).sendMessage(any());
            verify(failed, times(1)).sendMessage(any());
            verify(closed, never()).sendMessage(any());
        } finally {
            handler.shutdown();
        }
    }
}
