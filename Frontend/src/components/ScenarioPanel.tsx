import { formatNumber } from "../utils/format";
import Dropdown from "./Dropdown";

export type ScenarioObjective = {
  id: number;
  description: string;
  type: string;
  parameters: Record<string, number>;
};

export type ScenarioEvent = {
  id: number;
  description: string;
  type: string;
};

export type Scenario = {
  id: number;
  name: string;
  description: string;
  launchSite: { id: number; name: string } | null;
  objectivesInOrder?: boolean | null;
  objectives: ScenarioObjective[];
  events: ScenarioEvent[];
};

export type MissionRun = {
  status: "IN_PROGRESS" | "COMPLETED" | "FAILED";
  score?: number | null;
  elapsedSeconds: number;
  completedObjectiveIds: number[];
  failedObjectiveIds: number[];
  triggeredEventIds: number[];
};

const EARTH_MEAN_RADIUS_KM = 6371;

// Circle distance between two points, matching the backend's haversine check
function groundDistanceKm(latitude1: number, longitude1: number, latitude2: number, longitude2: number): number {
  const toRadians = (degrees: number) => degrees * Math.PI / 180;
  const deltaLatitude = toRadians(latitude2 - latitude1);
  const deltaLongitude = toRadians(longitude2 - longitude1);
  const a = Math.sin(deltaLatitude / 2) ** 2
    + Math.cos(toRadians(latitude1)) * Math.cos(toRadians(latitude2)) * Math.sin(deltaLongitude / 2) ** 2;
  return 2 * EARTH_MEAN_RADIUS_KM * Math.asin(Math.min(1, Math.sqrt(a)));
}

function formatElapsed(seconds: number): string {
  const total = Math.floor(seconds);
  const minutes = Math.floor(total / 60).toString().padStart(2, "0");
  return `${minutes}:${(total % 60).toString().padStart(2, "0")}`;
}

const statusStyles = {
  NOT_LAUNCHED: "text-slate-400 border-slate-600",
  IN_PROGRESS: "text-blue-300 border-blue-400",
  COMPLETED: "text-green-400 border-green-500",
  FAILED: "text-red-400 border-red-500"
};

// Objective types that are completed by acting inside a target zone, and what to do once there
const ZONE_OBJECTIVE_ACTIONS: Record<string, string> = {
  DEPLOY_PAYLOAD: "RELEASE PAYLOAD",
  TOGGLE_SOLAR_PANELS: "DEPLOY SOLAR PANELS",
};

// Live distance and altitude readouts for a zone objective, so the user knows when to act
function ZoneGuidance({ parameters, satellite, action }: { parameters: Record<string, number>; satellite: any; action: string }) {
  const distanceKm = groundDistanceKm(satellite.latitude, satellite.longitude, parameters.latitude, parameters.longitude);
  const altitudeKm = satellite.altitude / 1000;
  const minAltitudeKm = parameters.minAltitude == null ? null : parameters.minAltitude / 1000;
  const maxAltitudeKm = parameters.maxAltitude == null ? null : parameters.maxAltitude / 1000;

  const inRegion = distanceKm <= parameters.radiusKm;
  const inAltitudeBand = (minAltitudeKm == null || altitudeKm >= minAltitudeKm)
    && (maxAltitudeKm == null || altitudeKm <= maxAltitudeKm);

  return (
    <div className="mt-2 flex flex-col gap-1 font-mono text-xs">
      <div className="flex justify-between">
        <span className="text-slate-400">DISTANCE TO TARGET:</span>
        <span className={inRegion ? "text-green-400" : "text-slate-200"}>{formatNumber(distanceKm)} / {formatNumber(parameters.radiusKm)} km</span>
      </div>
      {(minAltitudeKm != null || maxAltitudeKm != null) && (
        <div className="flex justify-between">
          <span className="text-slate-400">ALTITUDE:</span>
          <span className={inAltitudeBand ? "text-green-400" : "text-slate-200"}>
            {formatNumber(altitudeKm)} km ({formatNumber(minAltitudeKm)}–{maxAltitudeKm == null ? "∞" : formatNumber(maxAltitudeKm)})
          </span>
        </div>
      )}
      {inRegion && inAltitudeBand && (
        <div className="mt-1 text-center font-bold tracking-wider text-green-400 animate-pulse">IN TARGET ZONE: {action}</div>
      )}
    </div>
  );
}

type ScenarioPanelProps = {
  scenario: Scenario;
  scenarios: Scenario[];
  onSelectScenario: (scenarioId: number) => void;
  mission: MissionRun | null;
  satellite: any;
  launching: boolean;
  error: string;
  onLaunch: () => void;
  onViewDebrief: () => void;
  openingDebrief: boolean;
  className?: string;
  id?: string;
};

export default function ScenarioPanel({ scenario, scenarios, onSelectScenario, mission, satellite, launching, error, onLaunch, onViewDebrief, openingDebrief, className = "", id }: ScenarioPanelProps) {
  const status = mission?.status ?? "NOT_LAUNCHED";
  const timeLimitSeconds = 600;
  const remainingSeconds = Math.max(0, timeLimitSeconds - (mission?.elapsedSeconds ?? 0));
  const triggeredEvents = scenario.events.filter(event => mission?.triggeredEventIds.includes(event.id));
  const currentObjectiveId = scenario.objectives.find(objective =>
    !mission?.completedObjectiveIds.includes(objective.id) && !mission?.failedObjectiveIds.includes(objective.id))?.id;

  return (
    <div id={id} className={`absolute top-20 right-4 z-10 flex max-h-[calc(100vh-17rem)] w-90 flex-col gap-5 overflow-y-auto overscroll-contain rounded-lg border border-slate-700 bg-slate-900/80 p-5 shadow-lg backdrop-blur-md max-xl:top-auto max-xl:bottom-18 max-xl:left-2 max-xl:right-2 max-xl:h-[35vh] max-xl:max-h-none max-xl:w-auto max-xl:gap-4 max-xl:p-3 ${className}`}>
      <div className="rounded-lg border border-blue-500/70 bg-blue-500/10 p-3 shadow-[0_0_12px_rgba(59,130,246,0.35)]">
        <label htmlFor="scenario-select" className="mb-2 block text-xs font-bold tracking-widest text-blue-300">SELECT SCENARIO</label>
        <div className="relative">
          <Dropdown
            id="scenario-select"
            value={String(scenario.id)}
            onValueChange={next => onSelectScenario(Number(next))}
            disabled={mission != null || launching}
            triggerClassName="min-h-11 cursor-pointer rounded border-2 border-blue-400 bg-slate-950 py-2 pl-3 pr-9 text-sm font-bold text-slate-100 transition-colors hover:border-blue-300 disabled:cursor-not-allowed disabled:border-slate-600 disabled:opacity-60"
            options={(scenarios.length > 0 ? scenarios : [scenario]).map((option, index) => ({
              value: String(option.id),
              label: `Scenario #${index + 1}: ${option.name}`
            }))}
          />
          <span aria-hidden="true" className="pointer-events-none absolute inset-y-0 right-3 flex items-center text-xs text-blue-300">▼</span>
        </div>
        <p className="mt-2 text-[11px] text-slate-400">
          {mission ? "Scenario locked while the mission is running." : "Choose a scenario, then launch when ready."}
        </p>
      </div>

      <div>
        <div className="flex items-center justify-between border-b border-slate-700 pb-2 mb-3">
          <h2 className="text-xs font-bold tracking-widest text-slate-400">MISSION BRIEFING</h2>
          <span className={`px-2 py-0.5 border rounded text-[10px] font-bold tracking-wider ${statusStyles[status]}`}>
            {status === "IN_PROGRESS" ? (
              <>
                <span>Time Remaining:</span>{" "}
                <span>{formatElapsed(remainingSeconds)}</span>
              </>
            ) : status.replace("_", " ")}
          </span>
        </div>
        <h3 className="text-sm font-bold text-blue-300">{scenario.name}</h3>
        <p className="mt-2 text-xs text-slate-300">{scenario.description}</p>
        {scenario.launchSite && (
          <p className="mt-2 text-xs font-mono"><span className="text-slate-400">LAUNCH SITE:</span> {scenario.launchSite.name}</p>
        )}
        {mission && (
          <p className="mt-1 text-xs font-mono"><span className="text-slate-400">MISSION CLOCK:</span> T+ {formatElapsed(mission.elapsedSeconds)}</p>
        )}
      </div>

      <div>
        <h2 className="text-xs font-bold tracking-widest text-slate-400 border-b border-slate-700 pb-2 mb-3">OBJECTIVES</h2>
        {scenario.objectivesInOrder && (
          <p className="mb-3 text-[11px] text-slate-400">Complete these in order. Acting on a later step early fails the mission.</p>
        )}
        <ul className="flex flex-col gap-3">
          {scenario.objectives.map((objective, index) => {
            const completed = mission?.completedObjectiveIds.includes(objective.id);
            const failed = mission?.failedObjectiveIds.includes(objective.id);
            const zoneAction = ZONE_OBJECTIVE_ACTIONS[objective.type];
            // In ordered scenarios only the current step gets live guidance
            const isCurrent = !scenario.objectivesInOrder || objective.id === currentObjectiveId;
            return (
              <li key={objective.id} className="text-xs">
                <div className="flex gap-2">
                  <span className={completed ? "text-green-400" : failed ? "text-red-400" : "text-slate-500"}>
                    {completed ? "✓" : failed ? "✗" : "○"}
                  </span>
                  <span>{scenario.objectivesInOrder && <span className="font-bold text-slate-400">{index + 1}. </span>}{objective.description}</span>
                </div>
                {zoneAction && isCurrent && mission?.status === "IN_PROGRESS" && !completed && !failed && satellite && (
                  <ZoneGuidance parameters={objective.parameters} satellite={satellite} action={zoneAction} />
                )}
              </li>
            );
          })}
        </ul>
      </div>

      {triggeredEvents.length > 0 && (
        <div>
          <h2 className="text-xs font-bold tracking-widest text-slate-400 border-b border-slate-700 pb-2 mb-3">ALERTS</h2>
          <ul className="flex flex-col gap-2 text-xs text-yellow-400">
            {triggeredEvents.map(event => <li key={event.id}>⚠ {event.description}</li>)}
          </ul>
        </div>
      )}

      {!mission && (
        <button onClick={onLaunch} disabled={launching} className="px-4 py-3 border bg-blue-600 border-blue-500 hover:bg-blue-500 disabled:opacity-50 cursor-pointer transition-colors rounded text-sm font-bold tracking-widest">
          {launching ? "LAUNCHING..." : `LAUNCH FROM ${scenario.launchSite?.name.toUpperCase() ?? "LAUNCH SITE"}`}
        </button>
      )}
      {mission && mission.status !== "IN_PROGRESS" && (
        <button type="button" onClick={onViewDebrief} disabled={openingDebrief} className="px-4 py-3 border bg-blue-600 border-blue-500 hover:bg-blue-500 disabled:opacity-50 cursor-pointer transition-colors rounded text-sm font-bold tracking-widest">
          {openingDebrief ? "OPENING..." : "VIEW MISSION DEBRIEF"}
        </button>
      )}
      {error && <p className="text-xs text-red-400" role="alert">{error}</p>}
    </div>
  );
}
