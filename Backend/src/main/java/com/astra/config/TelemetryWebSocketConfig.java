package com.astra.config;

import com.astra.model.SimulationSession;
import com.astra.repository.SimulationSessionRepository;
import com.astra.service.TelemetryWebSocketHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Configuration
@EnableWebSocket
public class TelemetryWebSocketConfig implements WebSocketConfigurer {
    private static final Logger log = LoggerFactory.getLogger(TelemetryWebSocketConfig.class);
    private static final String ATTR_SIM_SESSION_ID = "simSessionId";

    private final TelemetryWebSocketHandler handler;
    private final SimulationSessionRepository simulationSessionRepository;
    private final String[] allowedOrigins;

    public TelemetryWebSocketConfig(
            TelemetryWebSocketHandler handler,
            SimulationSessionRepository simulationSessionRepository,
            @Value("${astra.telemetry.allowed-origins}") String[] allowedOrigins) {

        this.handler = handler;
        this.simulationSessionRepository = simulationSessionRepository;
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/telemetry")
                .addInterceptors(new SimulationSessionHandshakeInterceptor())
                .setAllowedOrigins(allowedOrigins);
    }

    /**
     * Intercepts the WebSocket handshake to validate the requested SimulationSession UUID
     * and verify that the authenticated user owns the session.
     */
    private class SimulationSessionHandshakeInterceptor implements HandshakeInterceptor {

        @Override
        public boolean beforeHandshake(
                ServerHttpRequest request,
                ServerHttpResponse response,
                WebSocketHandler wsHandler,
                Map<String, Object> attributes) {

            var queryParams = UriComponentsBuilder.fromUri(request.getURI()).build().getQueryParams();
            String sessionIdParam = queryParams.getFirst("sessionId");

            if (sessionIdParam == null || sessionIdParam.isBlank()) {
                log.warn("Rejected WebSocket handshake: missing 'sessionId' query parameter");
                response.setStatusCode(HttpStatus.BAD_REQUEST);
                return false;
            }

            UUID sessionId;
            try {
                sessionId = UUID.fromString(sessionIdParam);
            } catch (IllegalArgumentException e) {
                log.warn("Rejected WebSocket handshake: invalid UUID '{}'", sessionIdParam);
                response.setStatusCode(HttpStatus.BAD_REQUEST);
                return false;
            }

            Optional<SimulationSession> sessionOpt = simulationSessionRepository.findWithUserById(sessionId);
            if (sessionOpt.isEmpty()) {
                log.warn("Rejected WebSocket handshake: SimulationSession {} not found", sessionId);
                response.setStatusCode(HttpStatus.NOT_FOUND);
                return false;
            }

            SimulationSession simSession = sessionOpt.get();

            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication == null
                    || !authentication.isAuthenticated()
                    || authentication instanceof AnonymousAuthenticationToken) {
                log.warn("Rejected WebSocket handshake: missing authenticated user for session {}", sessionId);
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }

            if (simSession.getUser() == null
                    || !authentication.getName().equals(simSession.getUser().getUsername())) {
                log.warn("Rejected WebSocket handshake: user '{}' does not own session {}",
                        authentication.getName(), sessionId);
                response.setStatusCode(HttpStatus.FORBIDDEN);
                return false;
            }

            attributes.put(ATTR_SIM_SESSION_ID, sessionId);
            return true;
        }

        @Override
        public void afterHandshake(
                ServerHttpRequest request,
                ServerHttpResponse response,
                WebSocketHandler wsHandler,
                Exception exception) {
        }
    }
}