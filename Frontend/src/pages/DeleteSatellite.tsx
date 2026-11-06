import { useEffect, useState } from "react";
import { API_URL, authFetch } from "../config/api";
import { getSimulationSettingsPath } from "../utils/navigation";
import ResumeSimulationButton from "../components/ResumeSimulationButton";

type Satellite = {
  id: number;
  name: string;
};

export default function DeleteSatellite() {
  const apiUrl = API_URL;
  const [satellites, setSatellites] = useState<Satellite[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [feedback, setFeedback] = useState<{ type: "success" | "error"; message: string } | null>(null);

  useEffect(() => {
    let isActive = true;

    async function loadSatellites() {
      try {
        const response = await authFetch(`${apiUrl}/api/satellites`);
        if (!response.ok) {
          throw new Error(`Unable to load satellites (${response.status}): ${response.statusText}`);
        }

        const data: Satellite[] = await response.json();
        if (isActive) setSatellites(data);
      } catch (error) {
        const message = error instanceof Error ? error.message : "Unable to load satellites.";
        if (isActive) setFeedback({ type: "error", message });
      } finally {
        if (isActive) setIsLoading(false);
      }
    }

    void loadSatellites();
    return () => { isActive = false; };
  }, [apiUrl]);

  async function deleteSatellite(form: HTMLFormElement) {
    const formData = new FormData(form);
    const selectedIds = formData.getAll("satelliteIds").map(String);

    if (selectedIds.length === 0) {
      const message = "Select at least one satellite to delete.";
      setFeedback({ type: "error", message });
      window.alert(message);
      return;
    }

    setIsSubmitting(true);
    setFeedback(null);

    try {
      const results = await Promise.all(selectedIds.map(async (id) => {
        try {
          const response = await authFetch(`${apiUrl}/api/satellites/${id}`, { method: "DELETE" });
          if (!response.ok) {
            const responseDetails = (await response.text()).trim();
            return { id, error: `Satellite ${id}: ${responseDetails || response.statusText} (${response.status})` };
          }
          return { id, error: null };
        } catch (error) {
          const details = error instanceof Error ? error.message : "Network error";
          return { id, error: `Satellite ${id}: ${details}` };
        }
      }));

      const deletedIds = new Set(results.filter((result) => !result.error).map((result) => result.id));
      const failures = results.filter((result) => result.error).map((result) => result.error);
      setSatellites((current) => current.filter((satellite) => !deletedIds.has(String(satellite.id))));

      const message = failures.length > 0
        ? `Deleted ${deletedIds.size} of ${selectedIds.length} satellites. ${failures.join(" ")}`
        : `Deleted ${deletedIds.size} satellite${deletedIds.size === 1 ? "" : "s"} successfully.`;
      setFeedback({ type: failures.length > 0 ? "error" : "success", message });
      window.alert(message);
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <main className="min-h-screen bg-slate-950 text-slate-200">
      <div className="absolute top-0 inset-x-0 h-14 z-10 bg-slate-900/80 backdrop-blur-md border-b border-slate-700 flex justify-between items-center px-6 shadow-lg">
        <div className="flex items-center gap-4 text-sm font-bold tracking-widest">
          <span className="text-blue-400">ASTRA MISSION CONTROL</span>
        </div>

        <div className="flex items-center gap-4">
          <a href={getSimulationSettingsPath()} className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider text-center">BACK</a>
        </div>
      </div>

      <div className="mx-auto max-w-2xl pt-14">
        <ul className="flex flex-col p-6">
          <li className="bg-slate-800 border border-slate-700 rounded p-4">
            <h2 className="text-lg font-bold mb-2">Delete Satellite</h2>
            <p className="text-sm text-slate-400">Select the satellites you want to delete.</p>
            <form onSubmit={(event) => { event.preventDefault(); void deleteSatellite(event.currentTarget); }}>
              {isLoading ? (
                <p role="status" className="mt-3 text-sm text-slate-400">Loading satellites...</p>
              ) : satellites.length === 0 ? (
                <p className="mt-3 text-sm text-slate-400">No satellites available.</p>
              ) : (
                <ul className="mt-3 divide-y divide-slate-700">
                  {satellites.map((satellite) => (
                    <li key={satellite.id} className="py-2">
                      <label className="flex cursor-pointer items-center gap-3 text-sm">
                        <input name="satelliteIds" type="checkbox" value={satellite.id} disabled={isSubmitting} />
                        <span>{satellite.name || `Satellite ${satellite.id}`}</span>
                        <span className="ml-auto text-xs text-slate-400">ID {satellite.id}</span>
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
                <button type="submit" disabled={isSubmitting || isLoading || satellites.length === 0} className="px-4 py-2 bg-blue-500 hover:bg-blue-600 disabled:opacity-50 rounded text-sm font-bold tracking-wider transition-colors">
                  {isSubmitting ? "Deleting..." : "Delete"}
                </button>
                {feedback?.type === "success" && <ResumeSimulationButton />}
              </div>
            </form>
          </li>
        </ul>
      </div>
    </main>
  );
}
