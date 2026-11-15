package com.astra.service.scenario;

import com.astra.model.MissionRun;
import com.astra.model.MissionStatus;
import com.astra.model.Satellite;
import com.astra.model.Scenario;
import com.astra.model.ScenarioEvent;
import com.astra.model.ScenarioEventType;
import com.astra.model.ScenarioObjective;
import com.astra.model.ScenarioObjectiveType;
import com.astra.model.User;
import com.astra.model.SimulationSession;
import com.astra.repository.MissionRunRepository;
import com.astra.repository.SatelliteRepository;
import com.astra.repository.SimulationSessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Runs scenarios: fires events whose triggers are met and evaluates objectives against the satellite's
 * state. Methods are synchronized because the simulation tick and user commands both update mission runs.
 */
@Service
public class ScenarioEngine {

    private final MissionRunRepository missionRunRepository;
    private final SatelliteRepository satelliteRepository;
    private final SimulationSessionRepository simulationSessionRepository;
    private final ScenarioTriggers triggers;
    private final Map<ScenarioEventType, ScenarioEventHandler> eventHandlers = new EnumMap<>(ScenarioEventType.class);
    private final Map<ScenarioObjectiveType, ScenarioObjectiveHandler> objectiveHandlers =
            new EnumMap<>(ScenarioObjectiveType.class);
    private final int timeLimitSeconds;

    @Autowired
    public ScenarioEngine(MissionRunRepository missionRunRepository, SatelliteRepository satelliteRepository,
            SimulationSessionRepository simulationSessionRepository, ScenarioTriggers triggers,
            List<ScenarioEventHandler> eventHandlers, List<ScenarioObjectiveHandler> objectiveHandlers,
            @Value("${astra.scenario.time-limit-seconds:600}") int timeLimitSeconds) {
        this.missionRunRepository = missionRunRepository;
        this.satelliteRepository = satelliteRepository;
        this.simulationSessionRepository = simulationSessionRepository;
        this.triggers = triggers;
        eventHandlers.forEach(handler -> this.eventHandlers.put(handler.type(), handler));
        objectiveHandlers.forEach(handler -> this.objectiveHandlers.put(handler.type(), handler));
        if (timeLimitSeconds <= 0) {
            throw new IllegalArgumentException("astra.scenario.time-limit-seconds must be positive");
        }
        this.timeLimitSeconds = timeLimitSeconds;
    }

    public ScenarioEngine(MissionRunRepository missionRunRepository, SatelliteRepository satelliteRepository,
            ScenarioTriggers triggers, List<ScenarioEventHandler> eventHandlers,
            List<ScenarioObjectiveHandler> objectiveHandlers) {
        this(missionRunRepository, satelliteRepository, null, triggers, eventHandlers, objectiveHandlers, 600);
    }

    public ScenarioEngine(MissionRunRepository missionRunRepository, SatelliteRepository satelliteRepository,
            ScenarioTriggers triggers, List<ScenarioEventHandler> eventHandlers,
            List<ScenarioObjectiveHandler> objectiveHandlers, int timeLimitSeconds) {
        this(missionRunRepository, satelliteRepository, null, triggers, eventHandlers, objectiveHandlers, timeLimitSeconds);
    }

    public int getTimeLimitSeconds() {
        return timeLimitSeconds;
    }

    public ScenarioEventHandler eventHandler(ScenarioEventType type) {
        ScenarioEventHandler handler = eventHandlers.get(type);
        if (handler == null) {
            throw new IllegalStateException("No handler registered for scenario event " + type);
        }
        return handler;
    }

    public ScenarioObjectiveHandler objectiveHandler(ScenarioObjectiveType type) {
        ScenarioObjectiveHandler handler = objectiveHandlers.get(type);
        if (handler == null) {
            throw new IllegalStateException("No handler registered for scenario objective " + type);
        }
        return handler;
    }

    public ScenarioTriggers triggers() {
        return triggers;
    }

    public synchronized MissionRun startMission(Satellite satellite, Scenario scenario) {
        User user = satellite.getSimulationSession() == null ? null : satellite.getSimulationSession().getUser();
        MissionRun run = missionRunRepository.save(new MissionRun(satellite.getId(), user, scenario));
        SimulationSession session = satellite.getSimulationSession();
        if (session != null && simulationSessionRepository != null) {
            session.setMissionRun(run);
            simulationSessionRepository.save(session);
        }
        return run;
    }

    public Optional<MissionRun> getMission(Long satelliteId) {
        return missionRunRepository.findBySatelliteId(satelliteId);
    }

    @Transactional
    public synchronized void removeMission(Long satelliteId) {
        missionRunRepository.findBySatelliteId(satelliteId).ifPresent(run -> {
            if (run.getStatus() == MissionStatus.IN_PROGRESS) {
                missionRunRepository.delete(run);
            }
        });
    }

    // Advances the mission clock, fires due events, then evaluates objectives
    @Transactional
    public synchronized void onTick(Satellite satellite, double elapsedSeconds) {
        Optional<MissionRun> activeRunOpt = activeRun(satellite);
        if (activeRunOpt.isEmpty()) {
            return;
        }

        MissionRun run = activeRunOpt.get();
        if (run.getStatus() != MissionStatus.IN_PROGRESS) {
            return;
        }

        // Advance the mission clock by the provided simulation delta.
        run.setElapsedSeconds(run.getElapsedSeconds() + elapsedSeconds);

        boolean satelliteChanged = false;
        for (ScenarioEvent event : run.getScenario().getEvents()) {
            if (!run.getTriggeredEventIds().contains(event.getId())
                    && triggers.isMet(event.getTriggerType(), event.getTriggerParameters(), satellite,
                            run.getElapsedSeconds())) {
                eventHandler(event.getType()).apply(satellite, event.getParameters());
                run.getTriggeredEventIds().add(event.getId());
                satelliteChanged = true;
            }
        }
        if (satelliteChanged) {
            satelliteRepository.save(satellite);
        }

        evaluateObjectives(run, satellite, MissionAction.TICK);

        // Deadline handling: once the configured (simulation) time limit is reached, a still-running
        // mission is marked failed. Events/objectives for this tick are evaluated first above.
        if (run.getStatus() == MissionStatus.IN_PROGRESS && run.getElapsedSeconds() >= timeLimitSeconds) {
            run.setStatus(MissionStatus.FAILED);
        }

        finalizeRun(run);
        missionRunRepository.save(run);
    }

    // Lets objectives react to a user command, using the satellite's state at the moment of the command
    @Transactional
    public synchronized void onAction(Satellite satellite, MissionAction action) {
        activeRun(satellite).ifPresent(run -> {
            if (run.getStatus() != MissionStatus.IN_PROGRESS) {
                return;
            }
            evaluateObjectives(run, satellite, action);

            if (run.getStatus() == MissionStatus.IN_PROGRESS && run.getElapsedSeconds() >= timeLimitSeconds) {
                run.setStatus(MissionStatus.FAILED);
            }

            finalizeRun(run);
            missionRunRepository.save(run);
        });
    }

    private Optional<MissionRun> activeRun(Satellite satellite) {
        return missionRunRepository.findBySatelliteId(satellite.getId())
                .filter(run -> run.getStatus() == MissionStatus.IN_PROGRESS);
    }

    /*
     * One action completes at most one objective, so e.g. a single payload drop can't satisfy two
     * DEPLOY_PAYLOAD objectives. Objectives only fail when the action completed none of them.
     */
    private void evaluateObjectives(MissionRun run, Satellite satellite, MissionAction action) {
        if (run.getStatus() != MissionStatus.IN_PROGRESS) {
            return;
        }
        if (Boolean.TRUE.equals(run.getScenario().getObjectivesInOrder())) {
            evaluateObjectivesInOrder(run, satellite, action);
            updateStatus(run);
            finalizeRun(run);
            return;
        }
        List<ScenarioObjective> failed = new ArrayList<>();
        for (ScenarioObjective objective : pendingObjectives(run)) {
            ObjectiveResult result = objectiveHandler(objective.getType())
                    .evaluate(satellite, action, objective.getParameters());
            if (result == ObjectiveResult.COMPLETED) {
                run.getCompletedObjectiveIds().add(objective.getId());
                failed.clear();
                break;
            }
            if (result == ObjectiveResult.FAILED) {
                failed.add(objective);
            }
        }
        failed.forEach(objective -> run.getFailedObjectiveIds().add(objective.getId()));
        updateStatus(run);
        finalizeRun(run);
    }

    /*
     * Only the first pending objective can be completed. Any later objective that reacts to the action
     * (completed or failed) was attempted too early, so it fails: e.g. deploying the payload before the
     * solar panels objective is done.
     */
    private void evaluateObjectivesInOrder(MissionRun run, Satellite satellite, MissionAction action) {
        List<ScenarioObjective> pending = pendingObjectives(run);
        if (pending.isEmpty()) {
            return;
        }
        ScenarioObjective current = pending.get(0);
        ObjectiveResult result = objectiveHandler(current.getType())
                .evaluate(satellite, action, current.getParameters());
        if (result == ObjectiveResult.COMPLETED) {
            run.getCompletedObjectiveIds().add(current.getId());
            return;
        }
        if (result == ObjectiveResult.FAILED) {
            run.getFailedObjectiveIds().add(current.getId());
            return;
        }
        for (ScenarioObjective later : pending.subList(1, pending.size())) {
            if (objectiveHandler(later.getType()).evaluate(satellite, action, later.getParameters())
                    != ObjectiveResult.PENDING) {
                run.getFailedObjectiveIds().add(later.getId());
            }
        }
    }

    private List<ScenarioObjective> pendingObjectives(MissionRun run) {
        return run.getScenario().getObjectives().stream()
                .filter(objective -> !run.getCompletedObjectiveIds().contains(objective.getId())
                        && !run.getFailedObjectiveIds().contains(objective.getId()))
                .toList();
    }

    private void updateStatus(MissionRun run) {
        if (run.getStatus() != MissionStatus.IN_PROGRESS) {
            return;
        }
        List<ScenarioObjective> objectives = run.getScenario().getObjectives();
        if (!run.getFailedObjectiveIds().isEmpty()) {
            run.setStatus(MissionStatus.FAILED);
        } else if (!objectives.isEmpty() && run.getCompletedObjectiveIds().size() == objectives.size()) {
            run.setStatus(MissionStatus.COMPLETED);
        }
    }

    private void finalizeRun(MissionRun run) {
        if (run.getStatus() != MissionStatus.COMPLETED && run.getStatus() != MissionStatus.FAILED) {
            return;
        }
        if (Boolean.TRUE.equals(run.getIsCompleted())) {
            return;
        }
        run.setIsCompleted(true);
        if (run.getFinishedAt() == null) {
            run.setFinishedAt(Instant.now());
        }
        run.calculateScore(timeLimitSeconds);
    }
}