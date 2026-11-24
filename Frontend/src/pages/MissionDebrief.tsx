import { useEffect, useState } from "react";
import { API_URL, authFetch } from "../config/api";
import { GUEST_DEBRIEF_KEY, useAuth } from "../context/AuthContext";

interface DebriefData {
  sessionId: string;
  missionRunId: number;
  status: string;
  elapsedSeconds: number;
  completedObjectives: number;
  failedObjectives: number;
  score: number;
  scenarioId: number | null;
}

export default function MissionDebrief() {
  const { setActiveSession, isGuest } = useAuth();
  const [sessionId, setSessionId] = useState<string | null>(null);
  const [debriefData, setDebriefData] = useState<DebriefData | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    // A guest's session no longer exists on the server; its debrief was handed over when it ended
    if (isGuest) {
      try {
        const stored = sessionStorage.getItem(GUEST_DEBRIEF_KEY);
        setDebriefData(stored ? JSON.parse(stored) : null);
      } catch {
        setDebriefData(null);
      }
      setLoading(false);
      return;
    }

    const params = new URLSearchParams(window.location.search);
    const id = params.get("sessionId") || localStorage.getItem("astra_session_id");
    setSessionId(id);

    if (!id) {
      setLoading(false);
      setError("Missing session identifier.");
      return;
    }

    let active = true;
    setLoading(true);
    setError("");
    authFetch(`${API_URL}/api/debrief/${id}`)
      .then(async (response) => {
        if (!response.ok) {
          throw new Error((await response.text()).trim() || `Unable to load debrief (${response.status})`);
        }
        return response.json();
      })
      .then((data) => {
        if (active) setDebriefData(data);
      })
      .catch((err) => {
        if (active) setError(err instanceof Error ? err.message : "Unable to load debrief.");
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, []);

  const success = debriefData?.status === "COMPLETED";

  const handleReturnToModeSelection = () => {
    sessionStorage.removeItem(GUEST_DEBRIEF_KEY);
    setActiveSession(null, null);
    window.location.assign("/mode-selection");
  };

  const handleViewLeaderboard = () => {
    const params = new URLSearchParams();
    if (sessionId && !isGuest) params.set("fromDebrief", sessionId);
    if (debriefData?.scenarioId != null) params.set("scenarioId", String(debriefData.scenarioId));
    const query = params.toString();
    const target = query ? `/leaderboard?${query}` : "/leaderboard";
    window.location.assign(target);
  };

  return (
    <main className="relative min-h-screen bg-slate-950 text-slate-200">
      <div className="absolute top-0 inset-x-0 h-14 z-10 bg-slate-900/80 backdrop-blur-md border-b border-slate-700 flex justify-between items-center px-6 shadow-lg">
        <div className="flex items-center gap-4 text-sm font-bold tracking-widest">
          <span className="text-blue-400">ASTRA MISSION CONTROL</span>
        </div>
      </div>

      <div className="mx-auto max-w-2xl px-4 pb-8 pt-20">
        <section className="rounded-lg border border-slate-700 bg-slate-900/80 p-5 shadow-lg shadow-black/20 sm:p-6">
          <h2 className="text-lg font-bold mb-2">Mission Debrief</h2>
          {loading && <p role="status" className="mt-3 text-sm text-slate-400">Loading debrief...</p>}
          {error && <p className="mt-3 text-sm text-red-400" role="alert">{error}</p>}
          {!loading && !error && debriefData && (
            <div className="mt-4 space-y-3">
              <p className={success ? "text-lg font-bold text-green-400" : "text-lg font-bold text-red-400"}>
                {success ? "Mission Completed" : "Mission Failed"}
              </p>
              <div className="divide-y divide-slate-700 rounded-md border border-slate-700">
                <div className="flex justify-between px-4 py-2 text-sm">
                  <span className="text-slate-400">Elapsed Time</span>
                  <span>{debriefData.elapsedSeconds.toFixed(1)} s</span>
                </div>
                <div className="flex justify-between px-4 py-2 text-sm">
                  <span className="text-slate-400">Completed Objectives</span>
                  <span>{debriefData.completedObjectives}</span>
                </div>
                <div className="flex justify-between px-4 py-2 text-sm">
                  <span className="text-slate-400">Failed Objectives</span>
                  <span>{debriefData.failedObjectives}</span>
                </div>
                <div className="flex justify-between px-4 py-2 text-sm">
                  <span className="text-slate-400">Score</span>
                  <span>{debriefData.score.toFixed(1)}</span>
                </div>
              </div>
            </div>
          )}
          {isGuest && !loading && (
            <p className="mt-4 rounded-md border border-amber-500/40 bg-amber-500/10 px-3 py-2 text-xs text-amber-300" role="note">
              You played as a guest, so this mission wasn't saved and doesn't count toward the leaderboard.
            </p>
          )}
          {!loading && !error && !debriefData && (
            <p className="mt-3 text-sm text-slate-400">No debrief data available.</p>
          )}
          <div className="mt-6 flex flex-wrap justify-center gap-3">
            <button
              type="button"
              onClick={handleReturnToModeSelection}
              className="rounded border bg-slate-800 border-slate-600 hover:bg-slate-700 px-4 py-2 text-xs font-bold tracking-wider transition-colors"
            >
              RETURN TO MODE SELECTION
            </button>
            <button
              type="button"
              onClick={handleViewLeaderboard}
              className="rounded border bg-blue-900/50 border-blue-400 hover:bg-blue-500 text-blue-200 px-4 py-2 text-xs font-bold tracking-wider transition-colors"
            >
              GLOBAL LEADERBOARD
            </button>
          </div>
        </section>
      </div>
    </main>
  );
}
