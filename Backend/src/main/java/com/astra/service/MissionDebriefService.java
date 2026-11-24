package com.astra.service;

import com.astra.dto.MissionDebriefResponse;
import com.astra.model.MissionRun;
import com.astra.model.MissionStatus;
import com.astra.model.SimulationSession;
import com.astra.repository.MissionRunRepository;
import com.astra.repository.SimulationSessionRepository;
import com.astra.repository.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

@Service
public class MissionDebriefService {

    private final SimulationSessionRepository simulationSessionRepository;
    private final MissionRunRepository missionRunRepository;

    public MissionDebriefService(SimulationSessionRepository simulationSessionRepository,
                                 MissionRunRepository missionRunRepository) {
        this.simulationSessionRepository = simulationSessionRepository;
        this.missionRunRepository = missionRunRepository;
    }

    @Transactional(readOnly = true)
    public Optional<MissionDebriefResponse> getMissionDebrief(UUID sessionId, String username) {
        SimulationSession session = simulationSessionRepository.findWithUserById(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));
        if (session.getUser() == null || !username.equals(session.getUser().getUsername())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized to view this debrief");
        }
        return debriefFor(session);
    }

    // The debrief of a finished mission, or empty while the mission is still running or there is none
    public Optional<MissionDebriefResponse> debriefFor(SimulationSession session) {
        MissionRun missionRun = session.getMissionRun();
        if (missionRun == null) {
            return Optional.empty();
        }
        if (missionRun.getStatus() != MissionStatus.COMPLETED && missionRun.getStatus() != MissionStatus.FAILED) {
            return Optional.empty();
        }
        return Optional.of(new MissionDebriefResponse(
                session.getId(),
                missionRun.getId(),
                missionRun.getStatus().name(),
                missionRun.getElapsedSeconds(),
                missionRun.getCompletedObjectiveIds().size(),
                missionRun.getFailedObjectiveIds().size(),
                missionRun.getScore(),
                missionRun.getScenario() == null ? null : missionRun.getScenario().getId()
        ));
    }
}
