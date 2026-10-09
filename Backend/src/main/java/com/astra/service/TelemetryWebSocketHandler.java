package com.astra.service;

import com.astra.dto.OrbitalTelemetry;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

@Component
public class TelemetryWebSocketHandler extends TextWebSocketHandler {
    private static final Logger log = LoggerFactory.getLogger(TelemetryWebSocketHandler.class);
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final JsonMapper mapper;
    private final ThreadPoolExecutor delivery = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1), Thread.ofPlatform().daemon().name("telemetry-delivery").factory(),
            new ThreadPoolExecutor.DiscardOldestPolicy());

    public TelemetryWebSocketHandler(JsonMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.put(session.getId(), session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session.getId());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        disconnect(session);
    }

    public void publish(List<OrbitalTelemetry> satellites) {
        publish(satellites, 1);
    }

    public void publish(List<OrbitalTelemetry> satellites, int speedMultiplier) {
        if (sessions.isEmpty()) return;
        var frame = new TelemetryFrame("orbital.telemetry", Instant.now().toString(), List.copyOf(satellites), speedMultiplier);
        delivery.execute(() -> broadcast(frame));
    }

    private void broadcast(TelemetryFrame frame) {
        try {
            TextMessage message = new TextMessage(mapper.writeValueAsString(frame));
            for (WebSocketSession session : sessions.values()) {
                try {
                    if (session.isOpen()) session.sendMessage(message);
                    else sessions.remove(session.getId());
                } catch (Exception exception) {
                    log.debug("Telemetry client {} disconnected", session.getId(), exception);
                    disconnect(session);
                }
            }
        } catch (Exception exception) {
            log.error("Could not serialize orbital telemetry", exception);
        }
    }

    private void disconnect(WebSocketSession session) {
        sessions.remove(session.getId());
        try {
            session.close(CloseStatus.SERVER_ERROR);
        } catch (IOException exception) {
            log.debug("Could not close telemetry client {}", session.getId(), exception);
        }
    }

    @PreDestroy
    public void shutdown() {
        delivery.shutdownNow();
        sessions.values().forEach(this::disconnect);
    }

    public record TelemetryFrame(String type, String timestamp, List<OrbitalTelemetry> satellites, int speedMultiplier) {}
}
