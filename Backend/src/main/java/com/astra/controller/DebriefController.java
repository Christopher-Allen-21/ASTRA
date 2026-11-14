package com.astra.controller;

import com.astra.dto.MissionDebriefResponse;
import com.astra.service.MissionDebriefService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class DebriefController {

    private final MissionDebriefService missionDebriefService;

    public DebriefController(MissionDebriefService missionDebriefService) {
        this.missionDebriefService = missionDebriefService;
    }

    @GetMapping("/debrief/{sessionId}")
    public ResponseEntity<MissionDebriefResponse> getDebrief(
            Authentication authentication,
            @PathVariable UUID sessionId) {
        Optional<MissionDebriefResponse> response = missionDebriefService.getMissionDebrief(sessionId, authentication.getName());
        return response.map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }
}
