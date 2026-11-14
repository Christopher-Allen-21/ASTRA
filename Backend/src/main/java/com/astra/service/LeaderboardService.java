package com.astra.service;

import com.astra.dto.LeaderboardRowResponse;
import com.astra.repository.MissionRunRepository;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class LeaderboardService {

    private final MissionRunRepository missionRunRepository;

    public LeaderboardService(MissionRunRepository missionRunRepository) {
        this.missionRunRepository = missionRunRepository;
    }

    @Transactional(readOnly = true)
    public List<LeaderboardRowResponse> getLeaderboard(int page, int size) {
        int boundedSize = Math.max(1, Math.min(size, 100));
        int boundedPage = Math.max(0, page);
        return missionRunRepository.aggregateLeaderboard(PageRequest.of(boundedPage, boundedSize));
    }
}
