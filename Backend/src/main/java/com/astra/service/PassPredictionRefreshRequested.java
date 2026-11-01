package com.astra.service;

import java.util.UUID;

public record PassPredictionRefreshRequested(UUID sessionId) {

    public UUID getSessionId() {
        return sessionId;
    }
}