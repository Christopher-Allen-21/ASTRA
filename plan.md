# Mission Debrief, Leaderboard, and Scenario Time Limit

## Goal

After a scenario reaches a terminal state, stop the simulation and show a debrief with the current user's results for that simulation. Let the user return to mode selection or open a global leaderboard. Enforce a configurable 10-minute scenario limit and preserve result history after satellites are deleted.

This is a guide to the implementation and the decisions to make; it intentionally avoids providing copy-and-paste code.

## Existing structure to build on

- `Backend/src/main/java/com/astra/service/scenario/ScenarioEngine.java` advances `MissionRun.elapsedSeconds`, evaluates objectives, and changes mission status to `COMPLETED` or `FAILED`.
- `Backend/src/main/java/com/astra/service/SimulationScheduler.java` calls the engine once per active simulation tick, passing the selected speed multiplier as elapsed simulation seconds. A paused session skips ticks, so the existing mission clock naturally pauses too.
- `Backend/src/main/java/com/astra/model/MissionRun.java` contains the owner, scenario, status, elapsed time, and completed/failed objective IDs.
- `Backend/src/main/java/com/astra/model/SimulationSession.java` owns one `MissionRun`. `MissionRun.satelliteId` is a unique scalar ID, not a JPA relationship to `Satellite`.
- Deleting a satellite calls `ScenarioEngine.removeMission`, which currently deletes its `MissionRun`; preserving terminal runs requires changing that lifecycle behavior.
- `ScenarioService.deleteScenario` currently blocks deleting any scenario referenced by a mission run. Keep that protection for historical records and update its error message to explain that the scenario has mission history.
- Inspect the current working tree's scenario-time-limit changes before implementing. The engine may already contain partial deadline handling; preserve and complete that work rather than duplicating it.
- The authenticated user's username is available from Spring Security's `Authentication`; frontend session state is managed by `Frontend/src/context/AuthContext.tsx`.
- Frontend routing is handled in `Frontend/src/App.tsx`. `Frontend/src/pages/MissionControl.tsx` polls mission status and already has a flow to end a simulation session. The in-session briefing is `Frontend/src/components/ScenarioPanel.tsx`.
- The backend currently uses Hibernate schema update in `Backend/src/main/resources/application.properties`; there is no dedicated migration tool in the current setup.

## Confirmed product rules

- The initial time limit is **600 simulation seconds**. Keep it configurable so it can be changed without editing scenario-engine logic.
- Simulation time, not wall-clock time, is authoritative. Pausing pauses the countdown; simulation speed controls how quickly the limit is reached in real time.
- Time expiry marks the mission failed.
- Debrief stats are limited to the simulation that just ended. The elapsed time shown there is the just-finished run's elapsed time.
- The leaderboard aggregates each player's lifetime scenario history and displays best successful completion time.
- Score per run:
  - 100 points for each completed objective.
  - A 500-point scenario-completion bonus on success.
  - Up to 100 additional points proportional to unused time, awarded only on success.
  - Failed runs keep objective points but get no success or time bonus.
- Rank players by lifetime total score, then completed missions, then username.
- Reuse `MissionRun` as both live progress and historical outcome. It is mutable while `IN_PROGRESS` and treated as frozen after `COMPLETED` or `FAILED`.
- Keep the scenario reference on historical runs; a scenario with any run history remains undeletable. Do not add a second entity that duplicates the run's outcome fields.

## Recommended implementation sequence

### 1. Add the configurable scenario deadline

**Primary files:** `Backend/src/main/resources/application.properties`, `Backend/src/main/java/com/astra/service/scenario/ScenarioEngine.java`; scenario-engine tests under `Backend/src/test/java/com/astra/service/scenario/`.

1. Add a clearly named application property for the scenario time limit, defaulting to 600 seconds. Allow an environment-variable override for deployment tuning.
2. Read the setting through a typed configuration mechanism (or the project's established property-injection pattern) instead of scattering a literal `600` through the engine. Validate that the configured value is positive so a bad deployment value does not silently disable or immediately expire scenarios.
3. In `ScenarioEngine.onTick`, keep advancing `elapsedSeconds` using the provided simulation delta. Once the configured deadline is reached, fail a still-running mission.
4. Ensure a terminal mission no longer fires future events or evaluates objectives. The engine already filters active runs by status, but make the timeout path use the same terminal-state behavior as objective failure.
5. Decide and document the exact-boundary rule. Recommended: on the tick that reaches the deadline, evaluate events/objectives for that tick first; if the mission is still in progress afterward, mark it failed. This makes an objective reached on the final allowed tick count while preventing further work on subsequent ticks.
6. Keep the frontend countdown informational if you add one; the backend clock must remain authoritative.

**Check:** Test just before, exactly at, and just after the deadline; verify a paused simulation adds no elapsed time and a speed multiplier advances the mission clock by the expected simulation delta.

### 2. Retain terminal mission runs and calculate score on the backend

**Primary files:** `Backend/src/main/java/com/astra/model/MissionRun.java`, `Backend/src/main/java/com/astra/service/scenario/ScenarioEngine.java`, `Backend/src/main/java/com/astra/service/SatelliteService.java`, `Backend/src/main/java/com/astra/service/ScenarioService.java`; related repositories and tests.

1. Extend `MissionRun` with the terminal data it does not yet hold, especially score and finish timestamp. Its existing status, elapsed time, objective IDs, owner, and scenario are enough for the remaining debrief/leaderboard facts.
2. Keep the model mutable while a run is in progress because the engine updates elapsed time and objectives. Treat it as immutable after a terminal status: centralize finalization, reject later state changes, and ensure the scheduler's normal active-run filter continues to exclude it.
3. Calculate the score on the backend at the moment the run becomes `COMPLETED` or `FAILED`; never accept a score supplied by the browser. Use the confirmed formula and clamp the time bonus to 0–100. Award no time bonus when the run fails or has no time remaining.
4. Make finalization transactional and one-time. Since a terminal run remains stored, protect against repeated tick/action processing or retries changing its score/finish time or awarding points again.
5. Change satellite deletion so an `IN_PROGRESS` mission run is removed with its satellite, but a `COMPLETED` or `FAILED` run is retained. The run's scalar `satelliteId` can remain as its historical source identifier; there is no Satellite entity relationship to detach.
6. Preserve the existing scenario-deletion guard for historical rows and make its conflict message accurate: a scenario cannot be deleted while mission history refers to it. Do not cascade-delete runs when a scenario deletion is attempted.
7. `SimulationSession` currently owns its mission run with `CascadeType.ALL`; there is no session-deletion flow today. Preserve existing behavior for now, but if session deletion or archival cleanup is introduced later, ensure it cannot erase leaderboard history.
8. Cover objective-driven completion/failure and deadline-driven failure. Test that deleting the satellite leaves terminal runs available while an in-progress run is cleaned up.

**Check:** Complete a run, fail a run, and time out a run; inspect their persisted scores. Delete each corresponding satellite and confirm terminal `MissionRun` records remain. Confirm an in-progress run is still removed.

### 3. Expose owner-scoped debrief data and aggregated leaderboard data

**Primary files:** add DTOs/controllers/services/repository queries under `Backend/src/main/java/com/astra/`; follow patterns in `ScenarioController.java`, `SimulationSessionController.java`, and existing repositories.

1. Add an authenticated debrief endpoint that returns the terminal `MissionRun` for a simulation session belonging to the current user. Resolve the current user from `Authentication`; do not trust a user ID supplied by the browser.
2. The debrief response should include the just-finished run's status, elapsed time, completed and failed objective counts, and score, plus completed/failed mission counts for that simulation. Keep the response purpose-built instead of returning JPA entities directly.
3. Add an authenticated leaderboard endpoint that aggregates retained `MissionRun` records for all players. Each row should include username, lifetime total score, completed and failed mission counts, and best successful completion time. Rank on the server using the confirmed score/completion/username ordering.
4. Use database-side aggregation or a bounded/paginated query if the result set can grow; do not load every result into memory and recompute the full table on every request.
5. Add endpoint tests for an owner retrieving their debrief, a user being unable to retrieve another player's debrief, and leaderboard aggregates/ranking across multiple users. Ensure failed runs contribute to failure counts and partial objective points but not best successful time, and retained runs still contribute after satellite deletion.

**Check:** Use two test users with multiple attempts and confirm each sees only their own debrief while both appear in the global board with correctly aggregated lifetime values.

### 4. Add debrief and leaderboard screens and connect terminal mission flow

**Primary files:** add frontend pages under `Frontend/src/pages/`; update `Frontend/src/App.tsx`, `Frontend/src/pages/MissionControl.tsx`, and the existing mode-selection flow. Follow current `authFetch` and component styling patterns.

1. Add a mission-debrief page that fetches its data from the authenticated debrief endpoint. Present success/failure clearly and show the current simulation's mission counts, elapsed time, objective counts, and score.
2. Add a leaderboard page that loads server-ranked rows and shows each player's username, total score, completed/failed counts, and best successful completion time. Include loading, empty, and API-error states.
3. When `MissionControl` observes a terminal mission status, stop polling and end/hibernate the active simulation through the existing session lifecycle. Preserve the completed session identifier long enough to request the debrief, then navigate to the debrief route. Guard this transition so repeated polls cannot issue duplicate navigation or finalization actions.
4. Extend `App.tsx` route handling so authenticated debrief and leaderboard pages are reachable without an active simulation session. Keep authentication required and leave unrelated active-session routing behavior unchanged.
5. The debrief's **Return to mode selection** action should clear the ended session from `AuthContext` and navigate to the existing mode-selection page. Its **Global leaderboard** action should open the leaderboard while preserving a way back to that debrief.
6. Ensure direct refresh/deep links work: the debrief should be able to reload using its session identifier and the backend must verify that identifier belongs to the logged-in user.
7. Keep server-computed score and ranking authoritative; the frontend only formats and displays response data.

**Check:** Test navigation for both successful and failed missions, return-to-mode-selection, debrief-to-leaderboard-and-back, page refresh, loading/errors, and a user attempting to change the debrief session identifier.

### 5. Add focused regression tests and update user/architecture documentation

**Primary files:** `Backend/src/test/java/com/astra/service/scenario/ScenarioEngineTest.java`, related backend service/controller tests, `Frontend/src/test/`, `Documentation/software-end-user-documentation.md`, and `Documentation/software-architecture-and-design-documentation.md`.

1. Add backend tests for deadline boundaries, objective completion at the deadline, post-terminal immutability, score formula, one-time finalization, user-scoped data, leaderboard aggregation/tie-breaking, and satellite deletion behavior.
2. Add frontend tests for status-triggered debrief navigation, debrief stats, action buttons, leaderboard rendering, and API error states. Use existing Vitest/testing-library conventions.
3. Update end-user documentation to explain the 10-minute simulation-time limit, what timeout means, score calculation, debrief actions, and leaderboard columns.
4. Update architecture documentation to explain that `MissionRun` is live while in progress and becomes a durable historical record at a terminal state; describe backend authority for score/time/ranking and the satellite/scenario deletion rules.
5. Since production uses Hibernate schema update today, verify how deployment schema changes are applied and back up/inspect the production database before rollout. Do not assume a local H2 test proves the production schema has been updated.

## Completion checklist

- The default limit is 600 simulation seconds and can be changed through configuration without editing objective logic.
- Pause and speed controls affect the timer consistently with the existing mission clock.
- Deadline expiry is persisted as a failed outcome and does not leave a simulation running in the background.
- Terminal `MissionRun` records and scores are finalized once, calculated server-side, and survive satellite deletion.
- Scenarios referenced by mission history cannot be deleted, and the API explains that constraint clearly.
- Debrief data is restricted to the current player and the just-finished simulation.
- The global board aggregates all players' scenario history and ranks with the agreed tie-break rules.
- Both terminal outcomes lead to a usable debrief, and the user can return to mode selection or view the global board.
- Focused backend/frontend tests and the relevant documentation are updated.

## Detailed implementation guide (Parts 3–5)

### Part 3 — Backend debrief and leaderboard

#### 3.1 DTOs
Create purpose-built DTOs instead of returning JPA entities.

`Backend/src/main/java/com/astra/dto/MissionDebriefResponse.java`
```java
public record MissionDebriefResponse(
    Long sessionId,
    Long missionRunId,
    String status,
    double elapsedSeconds,
    int completedObjectives,
    int failedObjectives,
    double score
) {}
```

`Backend/src/main/java/com/astra/dto/LeaderboardRowResponse.java`
```java
public record LeaderboardRowResponse(
    String username,
    double totalScore,
    long completedMissions,
    long failedMissions,
    Double bestSuccessfulCompletionTime
) {}
```

#### 3.2 Repository aggregation
Add queries to `MissionRunRepository` that aggregate in the database. Keep aggregation bounded/paginated.

```java
@Query("""
    select new com.astra.dto.LeaderboardRowResponse(
        mr.user.username,
        coalesce(sum(mr.score), 0.0),
        sum(case when mr.status = 'COMPLETED' then 1 else 0 end),
        sum(case when mr.status = 'FAILED' then 1 else 0 end),
        min(case when mr.status = 'COMPLETED' then mr.elapsedSeconds else null end)
    )
    from MissionRun mr
    group by mr.user.username
    order by coalesce(sum(mr.score), 0.0) desc,
             sum(case when mr.status = 'COMPLETED' then 1 else 0 end) desc,
             mr.user.username asc
""")
List<LeaderboardRowResponse> aggregateLeaderboard(Pageable pageable);
```

Also add:
```java
Optional<MissionRun> findBySatelliteIdAndUser_Id(Long satelliteId, UUID userId);
boolean existsBySatelliteIdAndUser_Id(Long satelliteId, UUID userId);
```
If the debrief is resolved by session instead of satellite, add:
```java
Optional<MissionRun> findBySimulationSession_IdAndUser_Id(UUID sessionId, UUID userId);
```
and store/resolve the session id on `MissionRun` or through `SimulationSession.missionRun`.

#### 3.3 Debrief service
Create `MissionDebriefService`:
- Resolve the current user from `Authentication.getName()`.
- Resolve the session by id.
- Verify the session belongs to the current user.
- Verify the session has a terminal `MissionRun` (status `COMPLETED` or `FAILED`).
- Return counts from the just-finished run:
  - `completedObjectives = run.getCompletedObjectiveIds().size()`
  - `failedObjectives = run.getFailedObjectiveIds().size()`
  - `elapsedSeconds = run.getElapsedSeconds()`
  - `score = run.getScore()`

Do not accept a user id or score from the browser. Never return the JPA entity directly.

#### 3.4 Leaderboard service
Create `LeaderboardService`:
- Call `MissionRunRepository.aggregateLeaderboard(PageRequest.of(page, size))`.
- Return the server-ranked list.
- Keep default page size bounded (e.g. 25 or 50).

#### 3.5 Controllers
Add `DebriefController` and `LeaderboardController` (or extend existing controllers) under `/api`:

```java
@GetMapping("/debrief/{sessionId}")
public ResponseEntity<MissionDebriefResponse> getDebrief(
        Authentication authentication,
        @PathVariable UUID sessionId) { ... }

@GetMapping("/leaderboard")
public ResponseEntity<List<LeaderboardRowResponse>> getLeaderboard(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size) { ... }
```

Both endpoints require authentication. Return 403/404 when a user requests another player's debrief. Use the existing `@ExceptionHandler(ResponseStatusException.class)` pattern.

#### 3.6 Tests
- Owner can retrieve their debrief.
- A user cannot retrieve another user's debrief.
- Leaderboard aggregates across multiple users.
- Failed runs contribute failure counts and objective points but not best successful time.
- Retained runs still contribute after satellite deletion.

---

### Part 4 — Frontend debrief and leaderboard

#### 4.1 New pages
Create:
- `Frontend/src/pages/MissionDebrief.tsx`
- `Frontend/src/pages/Leaderboard.tsx`

Follow existing `authFetch` and component styling patterns.

`MissionDebrief.tsx`:
- Read `sessionId` from route/query or `AuthContext.activeSessionId`.
- Fetch `/api/debrief/{sessionId}`.
- Show success/failure clearly.
- Show mission counts, elapsed time, objective counts, and score.
- Buttons:
  - Return to mode selection: clear ended session from `AuthContext`, navigate to `/mode-selection`.
  - Global leaderboard: navigate to `/leaderboard` while preserving a way back (e.g. `/leaderboard?fromDebrief={sessionId}` or keep session id in context until cleared).

`Leaderboard.tsx`:
- Fetch `/api/leaderboard`.
- Render username, total score, completed/failed counts, best successful completion time.
- Include loading, empty, and API-error states.

#### 4.2 Routing
Update `Frontend/src/App.tsx`:
```tsx
import MissionDebrief from "./pages/MissionDebrief";
import Leaderboard from "./pages/Leaderboard";

// inside AppContent:
if (path === "/debrief") return <MissionDebrief />;
if (path === "/leaderboard") return <Leaderboard />;
```
Keep authentication required. Leave unrelated active-session routing unchanged. Debrief/leaderboard must be reachable without an active simulation session.

#### 4.3 MissionControl terminal transition
In `MissionControl.tsx`:
- Add a ref guard: `const debriefNavigated = useRef(false);`
- When `missionFinished` becomes true:
  1. Stop polling (already handled by `missionFinished`).
  2. Call existing session end/hibernate flow once.
  3. Preserve the completed session id long enough to request debrief.
  4. Navigate to `/debrief?sessionId={sessionId}` or set route state.
  5. Guard so repeated polls cannot issue duplicate navigation/finalization.

Example effect:
```tsx
useEffect(() => {
  if (!missionFinished || debriefNavigated.current) return;
  debriefNavigated.current = true;
  (async () => {
    await authenticatedFetch(`${apiUrl}/api/simulation/sessions/end`, { method: "POST" });
    const sessionId = localStorage.getItem("astra_session_id");
    setActiveSession(null, null);
    window.history.replaceState(null, "", `/debrief?sessionId=${sessionId}`);
  })();
}, [missionFinished]);
```
Ensure the debrief can reload using its session identifier and the backend verifies ownership.

#### 4.4 AuthContext
No major changes required, but debrief return action should call `setActiveSession(null, null)` before navigating to `/mode-selection`.

#### 4.5 Frontend tests
Use existing Vitest/testing-library conventions:
- Status-triggered debrief navigation.
- Debrief stats render.
- Action buttons work.
- Leaderboard rendering.
- API error states.

---

### Part 5 — Tests and documentation

#### 5.1 Backend tests
Add/extend tests for:
- Deadline boundaries: just before, exactly at, just after.
- Objective completion on the final allowed tick counts.
- Post-terminal immutability (no events/objectives/save).
- Score formula and clamping.
- One-time finalization.
- User-scoped debrief access.
- Leaderboard aggregation and tie-breaking.
- Satellite deletion: terminal runs remain, in-progress run removed.

#### 5.2 Frontend tests
Add Vitest tests for:
- Terminal status triggers debrief navigation once.
- Debrief stats and buttons.
- Leaderboard loading/empty/error states.

#### 5.3 Documentation
Update:
- `Documentation/software-end-user-documentation.md`:
  - 10-minute simulation-time limit.
  - What timeout means.
  - Score calculation.
  - Debrief actions.
  - Leaderboard columns.
- `Documentation/software-architecture-and-design-documentation.md`:
  - `MissionRun` is live while in progress and durable after terminal.
  - Backend authority for score/time/ranking.
  - Satellite/scenario deletion rules.

#### 5.4 Deployment/schema
- Verify production schema changes because Hibernate schema update is used.
- Back up and inspect the production database before rollout.
- Do not assume local H2 proves production schema updates.
```<|end|><|start|><|start|>assistant to=edit<|channel|>analysis <|constrain|>xml<|message|><rfl:parameter name="path">
C:\Users\Brandon Pyle\Documents\GitHub\ASTRA\plan.md
