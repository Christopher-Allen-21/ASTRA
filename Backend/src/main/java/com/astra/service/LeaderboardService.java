package com.astra.service;

import com.astra.model.GroundStation;
import com.astra.model.SimulationMode;
import com.astra.model.SimulationSession;
import com.astra.repository.ContactWindowRepository;
import com.astra.repository.GroundStationRepository;
import com.astra.repository.SatelliteRepository;
import com.astra.repository.ScenarioRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class LeaderboardService {

    private final UserRepository userRepository;
    private final MissionRunRepository missionRunRepository;

    public LeaderboardService(UserRepository userRepository, MissionRunRepository missionRunRepository) {
        this.userRepository = userRepository;
        this.missionRunRepository = missionRunRepository;
    }

    // Call MissionRunRepository.aggregateLeaderboard(PageRequest.of(page, size)) to get the leaderboard data
    public List<LeaderboardEntry> getLeaderboard() {
        List<LeaderboardEntry> leaderboard = new ArrayList<>();
        List<User> users = userRepository.findAll();
        int numberOfPages = (int) Math.ceil((double) users.size() / 50);

        for (int page = 0; page < numberOfPages; page++) {
            PageRequest pageRequest = PageRequest.of(page, 50);
            missionRunRepository.aggregateLeaderboard(pageRequest).forEach(entry -> {
                leaderboard.add(new LeaderboardEntry(entry.getUserId(), entry.getUsername(), entry.getTotalScore(), entry.getTotalObjectivesCompleted(), entry.getTotalObjectivesFailed(), entry.getBestSuccessfulCompletionTime()));
            });
        }
        return leaderboard;
    }
}