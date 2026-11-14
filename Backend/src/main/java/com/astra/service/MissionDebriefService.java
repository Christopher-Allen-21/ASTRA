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
public class MissionDebriefService {

    private final UserRepository userRepository;
    private final MissionRunRepository missionRunRepository;

    public MissionDebriefService(UserRepository userRepository, MissionRunRepository missionRunRepository) {
        this.userRepository = userRepository;
        this.missionRunRepository = missionRunRepository;
    }

    public Optional<MissionDebriefResponse> getMissionDebrief(Long sessionId, UUID userId) {
        Optional<MissionRun> missionRunOpt = missionRunRepository.findBySimulationSession_IdAndUser_Id(sessionId, userId);
        if (missionRunOpt.isEmpty()) {
            return Optional.empty();
        }
        MissionRun missionRun = missionRunOpt.get();
        return Optional.of(
            new MissionDebriefResponse(
                missionRun.getSimulationSession().getId(),
                missionRun.getId(),
                missionRun.getStatus(),
                missionRun.getElapsedSeconds(),
                missionRun.getObjectivesCompleted(),
                missionRun.getObjectivesFailed(),
                missionRun.getScore()
            )
        );
    }
}