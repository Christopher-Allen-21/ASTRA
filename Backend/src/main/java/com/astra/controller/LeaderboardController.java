package com.astra.controller;

import com.astra.dto.LeaderboardRowResponse;
import com.astra.service.LeaderboardService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class LeaderboardController {

    private final LeaderboardService leaderboardService;

    public LeaderboardController(LeaderboardService leaderboardService) {
        this.leaderboardService = leaderboardService;
    }

    @GetMapping("/leaderboard")
    public ResponseEntity<List<LeaderboardRowResponse>> getLeaderboard(
            @RequestParam(required = false) Long scenarioId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return ResponseEntity.ok(leaderboardService.getLeaderboard(scenarioId, page, size));
    }
}
