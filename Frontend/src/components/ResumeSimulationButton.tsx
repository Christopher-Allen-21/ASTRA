import { useState } from "react";
import { API_URL, authFetch } from "../config/api";
import { getSimulationReturnPath } from "../utils/navigation";

export default function ResumeSimulationButton() {
  const [isResuming, setIsResuming] = useState(false);
  const [error, setError] = useState("");

  const resumeSimulation = async () => {
    setIsResuming(true);
    setError("");

    try {
      const response = await authFetch(`${API_URL}/api/simulation/pause`, {
        method: "POST",
        body: JSON.stringify({ paused: false })
      });

      if (!response.ok) throw new Error(`Unable to resume simulation (${response.status})`);

      window.location.assign(getSimulationReturnPath());
    } catch (resumeError) {
      setError(resumeError instanceof Error ? resumeError.message : "Unable to resume simulation");
      setIsResuming(false);
    }
  };

  return (
    <>
      <button type="button" onClick={resumeSimulation} disabled={isResuming} className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 disabled:opacity-50 rounded text-sm font-bold tracking-wider transition-colors">
        {isResuming ? "Resuming..." : "Resume Simulation"}
      </button>
      {error && <span role="alert" className="w-full text-center text-sm text-red-400">{error}</span>}
    </>
  );
}
