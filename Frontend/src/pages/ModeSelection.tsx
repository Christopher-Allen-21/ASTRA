import { useState } from "react";
import { API_URL, authFetch } from "../config/api";
import { useAuth, type SimulationMode } from "../context/AuthContext";

interface ModeOption {
  label: string;
  mode: SimulationMode;
  destination: string;
}

const modeOptions: ModeOption[] = [
  { label: "FREE PLAY", mode: "FREE_PLAY", destination: "/mission-control?scenario=freeplay" },
  { label: "SCENARIOS", mode: "SCENARIO", destination: "/mission-control?scenario=1" },
];

export default function ModeSelection() {
  const { setActiveSession, logout, isGuest } = useAuth();
  const [startingMode, setStartingMode] = useState<SimulationMode | null>(null);
  const [error, setError] = useState("");

  const startMode = async (option: ModeOption) => {
    setStartingMode(option.mode);
    setError("");

    try {
      const response = await authFetch(`${API_URL}/api/simulation/sessions`, {
        method: "POST",
        body: JSON.stringify({ mode: option.mode }),
      });

      if (!response.ok) {
        const body = await response.json().catch(() => null);
        throw new Error(body?.message || "Unable to start simulation session");
      }

      const session = await response.json();
      setActiveSession(session.id, session.mode as SimulationMode);
      window.location.assign(option.destination);
    } catch (startError) {
      setError(startError instanceof Error ? startError.message : "Unable to start simulation session");
      setStartingMode(null);
    }
  };

  const handleLogout = () => {
    logout();
    window.history.replaceState(null, "", "/login");
  };

  return (
    <main className="relative flex min-h-screen items-center justify-center bg-slate-950 px-5 py-16 text-slate-100 sm:px-8">
      <button
        type="button"
        onClick={handleLogout}
        disabled={startingMode !== null}
        className="absolute right-5 top-5 rounded border border-slate-600 bg-slate-800 px-4 py-2 text-xs font-bold tracking-wider text-slate-100 transition-colors hover:bg-slate-700 disabled:opacity-50 sm:right-8"
      >
        {isGuest ? "SIGN IN" : "LOG OUT"}
      </button>
      <div className="w-full max-w-4xl text-center">
        <h1 className="m-0 text-3xl font-extrabold tracking-[0.12em] text-blue-300 sm:text-4xl md:text-5xl">ASTRA MISSION CONTROL</h1>
        {isGuest && (
          <p className="mx-auto mt-6 max-w-2xl rounded-md border border-amber-500/40 bg-amber-500/10 px-4 py-3 text-sm text-amber-300" role="note">
            You're playing as a guest. Missions and free play work as normal, but nothing will be saved and achievements won't appear on the leaderboard. Sign in to keep your progress.
          </p>
        )}
        <div className="mx-auto mt-8 grid w-full max-w-2xl grid-cols-1 gap-4 sm:mt-12 sm:grid-cols-2 sm:gap-6">
          {modeOptions.map((option) => {
            const isStarting = startingMode === option.mode;
            return (
              <button
                key={option.mode}
                type="button"
                onClick={() => startMode(option)}
                disabled={startingMode !== null}
                className="flex min-h-12 items-center justify-center rounded border border-slate-600 bg-slate-800 px-6 py-6 text-lg font-bold text-slate-100 transition-colors hover:border-slate-500 hover:bg-slate-700 disabled:cursor-wait disabled:opacity-60 sm:text-xl"
              >
                {isStarting ? "STARTING..." : option.label}
              </button>
            );
          })}
        </div>
        <div className="mx-auto mt-8 w-full max-w-2xl">
          <a href="/leaderboard" className="flex min-h-12 items-center justify-center rounded border border-slate-600 bg-slate-800 px-6 py-6 text-lg font-bold text-slate-100 transition-colors hover:border-slate-500 hover:bg-slate-700 disabled:cursor-wait disabled:opacity-60 sm:text-xl">
            LEADERBOARD
          </a>
        </div>
        {error && <p className="mx-auto mt-6 max-w-xl rounded-md border border-red-500/40 bg-red-500/10 px-4 py-3 text-sm text-red-400" role="alert">{error}</p>}
      </div>
    </main>
  );
}
