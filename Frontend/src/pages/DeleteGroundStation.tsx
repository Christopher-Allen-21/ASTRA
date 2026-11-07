import { useEffect, useState } from "react";
import { API_URL, authFetch } from "../config/api";
import { getSimulationSettingsPath } from "../utils/navigation";
import ResumeSimulationButton from "../components/ResumeSimulationButton";

type GroundStation = {
  id: number;
  name: string;
};

export default function DeleteGroundStation() {
  const apiUrl = API_URL;
  const [groundStations, setGroundStations] = useState<GroundStation[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [feedback, setFeedback] = useState<{ type: "success" | "error"; message: string } | null>(null);

  useEffect(() => {
    let isActive = true;

    async function loadGroundStations() {
      try {
        const response = await authFetch(`${apiUrl}/api/ground-stations`);
        if (!response.ok) {
          throw new Error(`Unable to load ground stations (${response.status}): ${response.statusText}`);
        }

        const data: GroundStation[] = await response.json();
        if (isActive) setGroundStations(data);
      } catch (error) {
        const message = error instanceof Error ? error.message : "Unable to load ground stations.";
        if (isActive) setFeedback({ type: "error", message });
      } finally {
        if (isActive) setIsLoading(false);
      }
    }

    void loadGroundStations();
    return () => { isActive = false; };
  }, [apiUrl]);

  async function deleteGroundStation(form: HTMLFormElement) {
    const formData = new FormData(form);
    const selectedIds = formData.getAll("groundStationIds").map(String);

    if (selectedIds.length === 0) {
      const message = "Select at least one ground station to delete.";
      setFeedback({ type: "error", message });
      window.alert(message);
      return;
    }

    setIsSubmitting(true);
    setFeedback(null);

    try {
      const results = await Promise.all(selectedIds.map(async (id) => {
        try {
          const response = await authFetch(`${apiUrl}/api/ground-stations/${id}`, { method: "DELETE" });
          if (!response.ok) {
            const responseDetails = (await response.text()).trim();
            return { id, error: `Ground Station ${id}: ${responseDetails || response.statusText} (${response.status})` };
          }
          return { id, error: null };
        } catch (error) {
          const details = error instanceof Error ? error.message : "Network error";
          return { id, error: `Ground Station ${id}: ${details}` };
        }
      }));

      const deletedIds = new Set(results.filter((result) => !result.error).map((result) => result.id));
      const failures = results.filter((result) => result.error).map((result) => result.error);
      setGroundStations((current) => current.filter((groundStation) => !deletedIds.has(String(groundStation.id))));

      const message = failures.length > 0
        ? `Deleted ${deletedIds.size} of ${selectedIds.length} ground stations. ${failures.join(" ")}`
        : `Deleted ${deletedIds.size} ground station${deletedIds.size === 1 ? "" : "s"} successfully.`;
      setFeedback({ type: failures.length > 0 ? "error" : "success", message });
      window.alert(message);
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <main className="relative min-h-screen bg-slate-950 text-slate-200">
      <div className="absolute top-0 inset-x-0 h-14 z-10 bg-slate-900/80 backdrop-blur-md border-b border-slate-700 flex justify-between items-center px-6 shadow-lg">
        <div className="flex items-center gap-4 text-sm font-bold tracking-widest">
          <span className="text-blue-400">ASTRA MISSION CONTROL</span>
        </div>

        <div className="flex items-center gap-4">
          <a href={getSimulationSettingsPath()} className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider text-center">BACK</a>
        </div>
      </div>

      <div className="mx-auto max-w-2xl px-4 pb-8 pt-20">
        <section className="rounded-lg border border-slate-700 bg-slate-900/80 p-5 shadow-lg shadow-black/20 sm:p-6">
            <h2 className="text-lg font-bold mb-2">Delete Ground Station</h2>
            <p className="text-sm text-slate-400">Select the ground stations you want to delete.</p>
            <form className="astra-form mt-4" onSubmit={(event) => { event.preventDefault(); void deleteGroundStation(event.currentTarget); }}>
              {isLoading ? (
                <p role="status" className="mt-3 text-sm text-slate-400">Loading ground stations...</p>
              ) : groundStations.length === 0 ? (
                <p className="mt-3 text-sm text-slate-400">No ground stations available.</p>
              ) : (
                <ul className="mt-3 divide-y divide-slate-700">
                  {groundStations.map((groundStation) => (
                    <li key={groundStation.id} className="rounded-md py-2 transition-colors hover:bg-slate-800/70">
                      <label className="flex cursor-pointer items-center gap-3 text-sm">
                        <input name="groundStationIds" type="checkbox" value={groundStation.id} disabled={isSubmitting} className="bg-blue-900/50"/>
                        <span>{groundStation.name || `Ground Station ${groundStation.id}`}</span>
                        <span className="ml-auto text-xs text-slate-400">ID {groundStation.id}</span>
                      </label>
                    </li>
                  ))}
                </ul>
              )}
              {feedback && (
                <p role={feedback.type === "error" ? "alert" : "status"} className={`mt-3 text-sm ${feedback.type === "error" ? "text-red-400" : "text-green-400"}`}>
                  {feedback.message}
                </p>
              )}
              <div className="mt-4 flex flex-wrap justify-center gap-3">
                <button type="submit" disabled={isSubmitting || isLoading || groundStations.length === 0} className="rounded border bg-blue-900/50 border-blue-400 hover:bg-blue-500 text-blue-200 px-4 py-2 text-sm font-bold tracking-wider transition-colors disabled:opacity-50">
                  {isSubmitting ? "Deleting..." : "Delete"}
                </button>
                {feedback?.type === "success" && <ResumeSimulationButton />}
              </div>
            </form>
        </section>
      </div>
    </main>
  );
}
