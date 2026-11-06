package com.astra.service;

import com.astra.dto.OrbitalTelemetry;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;

@Component
public class TelemetryWebSocketHandler extends TextWebSocketHandler {
    private static final Logger log = LoggerFactory.getLogger(TelemetryWebSocketHandler.class);
    private static final String ATTR_SIM_SESSION_ID = "simSessionId";
    private static final long DISCONNECT_GRACE_PERIOD_SECONDS = 15L;

    // Maps SimulationSession UUID -> active WebSocket connections for that session
    private final Map<UUID, Set<WebSocketSession>> sessionSubscribers = new ConcurrentHashMap<>();

    // Tracks scheduled auto-hibernate tasks when a user disconnects (cancelled if they reconnect within 15s)
    private final Map<UUID, ScheduledFuture<?>> pendingHibernateTasks = new ConcurrentHashMap<>();

    private final JsonMapper mapper;
    private final SimulationScheduler simulationScheduler;

    // Expanded queue capacity so concurrent multi-user ticks don't overwrite each other
    private final ThreadPoolExecutor delivery = new ThreadPoolExecutor(
            2, 4, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(256),
            Thread.ofPlatform().daemon().name("telemetry-delivery-").factory(),
            new ThreadPoolExecutor.DiscardOldestPolicy()
    );

    // Scheduler for the 15-second disconnect grace period before pausing CPU propagation
    private final ScheduledExecutorService lifecycleScheduler = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().daemon().name("sim-presence-watchdog").factory()
    );

    public TelemetryWebSocketHandler(JsonMapper mapper, @Lazy SimulationScheduler simulationScheduler) {
        this.mapper = mapper;
        this.simulationScheduler = simulationScheduler;
    }

    /**
     * Publishes telemetry strictly to the WebSocket client(s) watching a specific SimulationSession.
     */
    public void publishToSession(UUID simSessionId, List<OrbitalTelemetry> satellites, int speedMultiplier) {
        Set<WebSocketSession> subscribers = sessionSubscribers.get(simSessionId);
        if (subscribers == null || subscribers.isEmpty()) {
            return;
        }
        var frame = new TelemetryFrame(
                "orbital.telemetry",
                Instant.now().toString(),
                List.copyOf(satellites),
                speedMultiplier
        );
        delivery.execute(() -> sendToSubscribers(simSessionId, subscribers, frame));
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession wsSession) {
        UUID simSessionId = extractSimulationSessionId(wsSession);
        if (simSessionId == null) {
            log.warn("Rejecting WebSocket connection {}: missing or invalid sessionId parameter", wsSession.getId());
            closeQuietly(wsSession, CloseStatus.BAD_DATA);
            return;
        }

        wsSession.getAttributes().put(ATTR_SIM_SESSION_ID, simSessionId);
        sessionSubscribers.computeIfAbsent(simSessionId, k -> ConcurrentHashMap.newKeySet()).add(wsSession);

        // Cancel any pending disconnect-hibernate timer (e.g., user refreshed the page)
        ScheduledFuture<?> pendingTask = pendingHibernateTasks.remove(simSessionId);
        if (pendingTask != null) {
            pendingTask.cancel(false);
            log.info("Cancelled pending hibernate for resumed session {}", simSessionId);
        }

        // Automatically start or resume the user's Orekit simulation loop
        log.info("WebSocket connected for SimulationSession {}. Starting/resuming simulation.", simSessionId);
        simulationScheduler.startOrResumeSession(simSessionId);
    }

    @Override
    protected void handleTextMessage(WebSocketSession wsSession, TextMessage message) {
        UUID simSessionId = (UUID) wsSession.getAttributes().get(ATTR_SIM_SESSION_ID);
        if (simSessionId == null) return;

        try {
            JsonNode payload = mapper.readTree(message.getPayload());
            String type = payload.path("type").asText("");

            switch (type) {
                case "USER_IDLE" -> {
                    log.info("User idle detected on session {}. Hibernating simulation to save CPU.", simSessionId);
                    simulationScheduler.stopAndHibernateSession(simSessionId);
                }
                case "USER_ACTIVE" -> {
                    log.info("User active again on session {}. Resuming simulation.", simSessionId);
                    simulationScheduler.startOrResumeSession(simSessionId);
                }
                default -> log.debug("Ignored unknown WebSocket message type '{}' for session {}", type, simSessionId);
            }
        } catch (Exception e) {
            log.debug("Failed to parse incoming WebSocket message from {}", wsSession.getId(), e);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession wsSession, CloseStatus status) {
        handleSessionDisconnect(wsSession);
    }

    @Override
    public void handleTransportError(WebSocketSession wsSession, Throwable exception) {
        handleSessionDisconnect(wsSession);
        closeQuietly(wsSession, CloseStatus.SERVER_ERROR);
    }

    private void handleSessionDisconnect(WebSocketSession wsSession) {
        UUID simSessionId = (UUID) wsSession.getAttributes().get(ATTR_SIM_SESSION_ID);
        if (simSessionId == null) return;

        Set<WebSocketSession> subscribers = sessionSubscribers.get(simSessionId);
        if (subscribers != null) {
            subscribers.remove(wsSession);
            if (subscribers.isEmpty()) {
                sessionSubscribers.remove(simSessionId);
                scheduleSessionHibernate(simSessionId);
            }
        }
    }

    /**
     * Waits 15 seconds after the user's last WebSocket closes before stopping the simulation,
     * allowing seamless browser page refreshes without tearing down the Orekit propagators.
     */
    private void scheduleSessionHibernate(UUID simSessionId) {
        pendingHibernateTasks.computeIfAbsent(simSessionId, id -> {
            log.info("No active WebSockets for session {}. Scheduling hibernate in {}s...", id, DISCONNECT_GRACE_PERIOD_SECONDS);
            return lifecycleScheduler.schedule(() -> {
                pendingHibernateTasks.remove(id);
                Set<WebSocketSession> currentSubs = sessionSubscribers.get(id);
                if (currentSubs == null || currentSubs.isEmpty()) {
                    log.info("Grace period expired for session {}. Stopping and hibernating simulation.", id);
                    simulationScheduler.stopAndHibernateSession(id);
                }
            }, DISCONNECT_GRACE_PERIOD_SECONDS, TimeUnit.SECONDS);
        });
    }

    private void sendToSubscribers(UUID simSessionId, Set<WebSocketSession> subscribers, TelemetryFrame frame) {
        try {
            TextMessage message = new TextMessage(mapper.writeValueAsString(frame));
            for (WebSocketSession wsSession : subscribers) {
                try {
                    if (wsSession.isOpen()) {
                        synchronized (wsSession) {
                            wsSession.sendMessage(message);
                        }
                    } else {
                        handleSessionDisconnect(wsSession);
                    }
                } catch (Exception exception) {
                    log.debug("Telemetry client {} disconnected for session {}", wsSession.getId(), simSessionId, exception);
                    handleSessionDisconnect(wsSession);
                    closeQuietly(wsSession, CloseStatus.SERVER_ERROR);
                }
            }
        } catch (Exception exception) {
            log.error("Could not serialize orbital telemetry for session {}", simSessionId, exception);
        }
    }

    /**
     * Extracts the SimulationSession UUID from either Handshake attributes or the query string (?sessionId=...).
     */
    private UUID extractSimulationSessionId(WebSocketSession wsSession) {
        Object attr = wsSession.getAttributes().get(ATTR_SIM_SESSION_ID);
        if (attr instanceof UUID uuid) {
            return uuid;
        }
        URI uri = wsSession.getUri();
        if (uri != null) {
            String param = UriComponentsBuilder.fromUri(uri).build().getQueryParams().getFirst("sessionId");
            if (param != null && !param.isBlank()) {
                try {
                    return UUID.fromString(param);
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private void closeQuietly(WebSocketSession wsSession, CloseStatus status) {
        try {
            if (wsSession.isOpen()) {
                wsSession.close(status);
            }
        } catch (IOException exception) {
            log.debug("Could not close telemetry client {}", wsSession.getId(), exception);
        }
    }

    @PreDestroy
    public void shutdown() {
        delivery.shutdownNow();
        lifecycleScheduler.shutdownNow();
        sessionSubscribers.values().forEach(set -> set.forEach(ws -> closeQuietly(ws, CloseStatus.GOING_AWAY)));
        sessionSubscribers.clear();
    }

    public record TelemetryFrame(String type, String timestamp, List<OrbitalTelemetry> satellites, int speedMultiplier) {}
}