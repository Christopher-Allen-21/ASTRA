import { useRef, useState } from "react";
import { API_URL, authFetch } from "../config/api";
import { getSimulationSettingsPath } from "../utils/navigation";
import ResumeSimulationButton from "../components/ResumeSimulationButton";

interface GroundStationPreset {
  name: string;
  latitude: number;
  longitude: number;
  altitude: number;
}

// Same coordinates as the scenario launch sites seeded by the backend
export const GROUND_STATION_PRESETS: GroundStationPreset[] = [
  { name: "Johnson Space Center", latitude: 29.5593, longitude: -95.09, altitude: 0 },
  { name: "Kennedy Space Center", latitude: 28.5729, longitude: -80.649, altitude: 0 },
];

export default function CreateGroundStation() {
  const apiUrl = API_URL;
  const formRef = useRef<HTMLFormElement | null>(null);
  const isFreePlay = localStorage.getItem("astra_mode") === "FREE_PLAY";

  // Fills the form with a preset; the values can still be edited before creating
  const applyPreset = (preset: GroundStationPreset) => {
    const form = formRef.current;
    if (!form) return;
    const setField = (name: string, value: string | number) => {
      const input = form.elements.namedItem(name);
      if (input instanceof HTMLInputElement) input.value = String(value);
    };
    setField("name", preset.name);
    setField("latitude", preset.latitude);
    setField("longitude", preset.longitude);
    setField("altitude", preset.altitude);
    setFeedback(null);
  };
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [feedback, setFeedback] = useState<{ type: "success" | "error"; message: string } | null>(null);

  async function createGroundStation(form: HTMLFormElement) {
    const formData = new FormData(form);
    const numberField = (name: string) => Number(formData.get(name));

    setIsSubmitting(true);
    setFeedback(null);

    try {
      const response = await authFetch(`${apiUrl}/api/ground-stations`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          altitude: numberField("altitude"),
          latitude: numberField("latitude"),
          longitude: numberField("longitude"),
          name: formData.get("name")
        })
      });

      if (!response.ok) {
        const responseDetails = (await response.text()).trim();
        const message = `Could not create ground station (${response.status}): ${responseDetails || response.statusText}`;
        setFeedback({ type: "error", message });
        window.alert(message);
        return;
      }

      const message = "Ground station created successfully.";
      setFeedback({ type: "success", message });
      window.alert(message);
    } catch (error) {
      const details = error instanceof Error ? error.message : "Unknown network error";
      const message = `Could not reach the server. Check your connection and try again. (${details})`;
      setFeedback({ type: "error", message });
      window.alert(message);
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <main className="relative min-h-screen bg-slate-950 text-slate-200">
      <div className="absolute top-0 inset-x-0 h-14 z-10 bg-slate-900/80 backdrop-blur-md border-b border-slate-700 flex justify-between items-center px-6 shadow-lg">
        <div className="flex items-center gap-2 font-bold tracking-widest sm:gap-4">
          <a href={getSimulationSettingsPath()} className="rounded border border-slate-600 bg-slate-800 px-2 py-2 text-xs font-bold tracking-wider transition-colors hover:bg-slate-700 disabled:opacity-50 sm:px-4">← BACK</a>
          <span className="text-[10px] text-blue-400 sm:text-sm">ASTRA MISSION CONTROL</span>
        </div>
      </div>

      <div className="mx-auto max-w-2xl px-4 pb-8 pt-20">
        <section className="rounded-lg border border-slate-700 bg-slate-900/80 p-5 shadow-lg shadow-black/20 sm:p-6">
            <h2 className="text-lg font-bold mb-2">Create Ground Station</h2>
            <p className="text-sm text-slate-400">This is where you can create a new ground station for your mission.</p>
            {isFreePlay && (
              <div className="mt-4">
                <span className="text-xs font-bold tracking-widest text-slate-400">DEFAULT LOCATIONS</span>
                <div className="mt-2 flex flex-wrap gap-2">
                  {GROUND_STATION_PRESETS.map((preset) => (
                    <button
                      key={preset.name}
                      type="button"
                      onClick={() => applyPreset(preset)}
                      className="rounded border border-slate-600 bg-slate-800 px-3 py-2 text-xs font-bold tracking-wider transition-colors hover:bg-slate-700"
                    >
                      {preset.name}
                    </button>
                  ))}
                </div>
              </div>
            )}
            <form ref={formRef} className="astra-form mt-4" onSubmit={(event) => { event.preventDefault(); void createGroundStation(event.currentTarget); }}>
              <input name="name" type="text" placeholder="Name" required />
              <input name="latitude" type="number" step="any" placeholder="Latitude" required />
              <input name="longitude" type="number" step="any" placeholder="Longitude" required />
              <input name="altitude" type="number" step="any" placeholder="Altitude" required />
              {feedback && (
                <p role={feedback.type === "error" ? "alert" : "status"} className={`mt-3 text-sm ${feedback.type === "error" ? "text-red-400" : "text-green-400"}`}>
                  {feedback.message}
                </p>
              )}
              <div className="mt-4 flex flex-wrap justify-center gap-3">
                <button type="submit" disabled={isSubmitting} className="rounded border bg-blue-900/50 border-blue-400 hover:bg-blue-500 text-blue-200 px-4 py-2 text-sm font-bold tracking-wider transition-colors disabled:opacity-50">
                  {isSubmitting ? "Creating..." : "Create"}
                </button>
                {feedback?.type === "success" && <ResumeSimulationButton />}
              </div>
            </form>
        </section>
      </div>
    </main>
  );
}
