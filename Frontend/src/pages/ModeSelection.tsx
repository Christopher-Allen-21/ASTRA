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
  { label: "SCENARIO #1", mode: "SCENARIO", destination: "/mission-control?scenario=1" },
];

export default function ModeSelection() {
  const { setActiveSession, logout } = useAuth();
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
    <main className="relative flex min-h-screen items-start justify-center bg-slate-950 px-5 pb-12 pt-16 text-slate-100 sm:pt-24 md:pt-32 sm:px-8">
      <button
        type="button"
        onClick={handleLogout}
        disabled={startingMode !== null}
        className="absolute right-5 top-5 rounded border border-slate-600 bg-slate-950 px-4 py-2 text-xs font-bold tracking-wider text-slate-100 transition-colors hover:bg-slate-800 disabled:opacity-50 sm:right-8"
      >
        LOG OUT
      </button>
      <div className="w-full max-w-4xl text-center">
        <h1 className="m-0 text-4xl font-extrabold tracking-[0.12em] text-blue-300! sm:text-5xl md:text-6xl">ASTRA MISSION CONTROL</h1>
        <div className="mx-auto mt-12 grid w-full max-w-2xl grid-cols-1 gap-4 sm:grid-cols-2 sm:gap-6">
          {modeOptions.map((option) => {
            const isStarting = startingMode === option.mode;
            return (
              <button
                key={option.mode}
                type="button"
                onClick={() => startMode(option)}
                disabled={startingMode !== null}
                className="flex min-h-12 items-center justify-center cursor-pointer rounded border border-slate-600 bg-slate-950 px-6 py-6 text-lg font-bold text-slate-100 transition-colors hover:bg-slate-800 disabled:cursor-wait disabled:opacity-60 sm:text-xl"
              >
                {isStarting ? "STARTING..." : option.label}
              </button>
            );
          })}
        </div>
        {error && <p className="mx-auto mt-6 max-w-xl text-sm text-red-400">{error}</p>}
      </div>
    </main>
  );
}
