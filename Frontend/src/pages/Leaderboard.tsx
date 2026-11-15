import { useEffect, useState } from "react";
import { API_URL, authFetch } from "../config/api";

interface LeaderboardRow {
  username: string;
  totalScore: number;
  completedMissions: number;
  failedMissions: number;
  bestSuccessfulCompletionTime: number | null;
}

interface ScenarioSummary {
  id: number;
  name: string;
}

export default function Leaderboard() {
  const [rows, setRows] = useState<LeaderboardRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [scenarios, setScenarios] = useState<ScenarioSummary[]>([]);
  const [selectedScenarioId, setSelectedScenarioId] = useState<number | null>(null);

  const params = new URLSearchParams(window.location.search);
  const fromDebrief = params.get("fromDebrief");

  // Load the scenarios for the tabs; open the one named in the URL (e.g. from a debrief), else Scenario #1
  useEffect(() => {
    let active = true;
    authFetch(`${API_URL}/api/scenarios`)
      .then(async (response) => {
        if (!response.ok) {
          throw new Error((await response.text()).trim() || `Unable to load scenarios (${response.status})`);
        }
        return response.json();
      })
      .then((data: ScenarioSummary[]) => {
        if (!active) return;
        const sorted = [...(Array.isArray(data) ? data : [])].sort((a, b) => a.id - b.id);
        setScenarios(sorted);
        const requested = Number(new URLSearchParams(window.location.search).get("scenarioId"));
        const initial = sorted.find(scenario => scenario.id === requested) ?? sorted[0];
        if (initial) {
          setSelectedScenarioId(initial.id);
        } else {
          setLoading(false);
        }
      })
      .catch((err) => {
        if (!active) return;
        setError(err instanceof Error ? err.message : "Unable to load scenarios.");
        setLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    if (selectedScenarioId == null) return;
    let active = true;
    setLoading(true);
    setError("");
    authFetch(`${API_URL}/api/leaderboard?scenarioId=${selectedScenarioId}`)
      .then(async (response) => {
        if (!response.ok) {
          throw new Error((await response.text()).trim() || `Unable to load leaderboard (${response.status})`);
        }
        return response.json();
      })
      .then((data) => {
        if (active) setRows(Array.isArray(data) ? data : []);
      })
      .catch((err) => {
        if (active) setError(err instanceof Error ? err.message : "Unable to load leaderboard.");
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, [selectedScenarioId]);

  const selectScenario = (scenarioId: number) => {
    setSelectedScenarioId(scenarioId);
    const url = new URL(window.location.href);
    url.searchParams.set("scenarioId", String(scenarioId));
    window.history.replaceState(window.history.state, "", `${url.pathname}${url.search}${url.hash}`);
  };

  const handleBack = () => {
    if (fromDebrief) {
      window.location.assign(`/debrief?sessionId=${encodeURIComponent(fromDebrief)}`);
    } else {
      window.location.assign("/mode-selection");
    }
  };

  return (
    <main className="relative min-h-screen bg-slate-950 text-slate-200">
      <div className="absolute top-0 inset-x-0 h-14 z-10 bg-slate-900/80 backdrop-blur-md border-b border-slate-700 flex justify-between items-center px-6 shadow-lg">
        <div className="flex items-center gap-4 text-sm font-bold tracking-widest">
          <span className="text-blue-400">ASTRA MISSION CONTROL</span>
        </div>
      </div>

      <div className="mx-auto max-w-4xl px-4 pb-8 pt-20">
        <section className="rounded-lg border border-slate-700 bg-slate-900/80 p-5 shadow-lg shadow-black/20 sm:p-6">
          <h2 className="text-lg font-bold mb-2">Global Leaderboard</h2>
          {scenarios.length > 0 && (
            <div role="tablist" aria-label="Scenarios" className="mt-3 flex flex-wrap gap-2 border-b border-slate-700 pb-3">
              {scenarios.map((scenario, index) => {
                const selected = scenario.id === selectedScenarioId;
                return (
                  <button
                    key={scenario.id}
                    type="button"
                    role="tab"
                    aria-selected={selected}
                    onClick={() => selectScenario(scenario.id)}
                    title={scenario.name}
                    className={`rounded border px-3 py-2 text-xs font-bold tracking-wider transition-colors ${selected ? "border-blue-400 bg-blue-600 text-white" : "border-slate-600 bg-slate-800 text-slate-300 hover:bg-slate-700"}`}
                  >
                    SCENARIO #{index + 1}
                  </button>
                );
              })}
            </div>
          )}
          {scenarios.find(scenario => scenario.id === selectedScenarioId) && (
            <p className="mt-3 text-sm font-bold text-blue-300">{scenarios.find(scenario => scenario.id === selectedScenarioId)?.name}</p>
          )}
          {loading && <p role="status" className="mt-3 text-sm text-slate-400">Loading leaderboard...</p>}
          {error && <p className="mt-3 text-sm text-red-400" role="alert">{error}</p>}
          {!loading && !error && rows.length === 0 && (
            <p className="mt-3 text-sm text-slate-400">No one has flown this scenario yet.</p>
          )}
          {!loading && !error && rows.length > 0 && (
            <div className="mt-4 overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-slate-700">
                    <th className="p-2 text-xs font-bold tracking-wider text-slate-400">Username</th>
                    <th className="p-2 text-xs font-bold tracking-wider text-slate-400">Total Score</th>
                    <th className="p-2 text-xs font-bold tracking-wider text-slate-400">Completed</th>
                    <th className="p-2 text-xs font-bold tracking-wider text-slate-400">Failed</th>
                    <th className="p-2 text-xs font-bold tracking-wider text-slate-400">Best Time</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-700">
                  {rows.map((row, index) => (
                    <tr key={index} className="transition-colors hover:bg-slate-800/70">
                      <td className="p-2 text-sm">{row.username}</td>
                      <td className="p-2 text-sm">{row.totalScore.toFixed(1)}</td>
                      <td className="p-2 text-sm">{row.completedMissions}</td>
                      <td className="p-2 text-sm">{row.failedMissions}</td>
                      <td className="p-2 text-sm">
                        {row.bestSuccessfulCompletionTime == null ? "-" : row.bestSuccessfulCompletionTime.toFixed(1)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          <div className="mt-6 flex flex-wrap justify-center gap-3">
            <button
              type="button"
              onClick={handleBack}
              className="rounded border bg-slate-800 border-slate-600 hover:bg-slate-700 px-4 py-2 text-xs font-bold tracking-wider transition-colors"
            >
              {fromDebrief ? "BACK TO DEBRIEF" : "RETURN TO MODE SELECTION"}
            </button>
          </div>
        </section>
      </div>
    </main>
  );
}
