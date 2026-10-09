package com.astra.config;

import com.astra.service.TelemetryWebSocketHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class TelemetryWebSocketConfig implements WebSocketConfigurer {
    private final TelemetryWebSocketHandler handler;
    private final String[] allowedOrigins;

    public TelemetryWebSocketConfig(
        TelemetryWebSocketHandler handler,
        @Value("${astra.telemetry.allowed-origins}") String[] allowedOrigins) {
            
        this.handler = handler;
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/telemetry").setAllowedOrigins(allowedOrigins);
    }
}
