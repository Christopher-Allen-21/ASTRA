import { useEffect, useState } from "react";
import { API_URL, authFetch } from "../config/api";
import { getSimulationSettingsPath } from "../utils/navigation";
import ResumeSimulationButton from "../components/ResumeSimulationButton";

type OrbitAltitudeType = "LEO" | "MEO" | "GEO" | "ABOVE_GEO" | "CUSTOM";
type OrbitPathType = "EQUATORIAL" | "INCLINED" | "POLAR" | "SUN_SYNCHRONOUS" | "HIGHLY_ELLIPTICAL" | "CUSTOM";
type GroundStation = { id: number; name: string };

export default function CreateSatellite() {
  const apiUrl = API_URL;
  const [groundStations, setGroundStations] = useState<GroundStation[]>([]);
  const [isLoadingGroundStations, setIsLoadingGroundStations] = useState(true);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [feedback, setFeedback] = useState<{ type: "success" | "error"; message: string } | null>(null);
  const [orbitAltitudeType, setOrbitAltitudeType] = useState<OrbitAltitudeType>("LEO");
  const [orbitPathType, setOrbitPathType] = useState<OrbitPathType>("EQUATORIAL");

  useEffect(() => {
    let isActive = true;

    async function loadGroundStations() {
      try {
        const response = await authFetch(`${apiUrl}/api/ground-stations`);
        if (!response.ok) {
          throw new Error(`Unable to load ground stations (${response.status}): ${response.statusText}`);
        }

        const stations: GroundStation[] = await response.json();
        if (isActive) setGroundStations(stations);
      } catch (error) {
        const message = error instanceof Error ? error.message : "Unable to load ground stations.";
        if (isActive) setFeedback({ type: "error", message });
      } finally {
        if (isActive) setIsLoadingGroundStations(false);
      }
    }

    void loadGroundStations();
    return () => { isActive = false; };
  }, [apiUrl]);

  async function createSatellite(form: HTMLFormElement) {
    const formData = new FormData(form);
    const numberField = (name: string) => Number(formData.get(name));
    const selectedAltitudeType = formData.get("orbitAltitudeType") as OrbitAltitudeType;
    const selectedPathType = formData.get("orbitPathType") as OrbitPathType;
    const requestBody: Record<string, string | number> = {
      name: String(formData.get("name")),
      mass: numberField("mass"),
      batteryLevel: numberField("batteryLevel"),
      launchSite: String(formData.get("launchSite")),
      orbitAltitudeType: selectedAltitudeType,
      orbitPathType: selectedPathType
    };

    if (selectedAltitudeType === "CUSTOM") {
      requestBody.semiMajorAxis = numberField("semiMajorAxis");
    }

    if (selectedPathType === "CUSTOM") {
      requestBody.eccentricity = numberField("eccentricity");
      requestBody.inclination = numberField("inclination");
      requestBody.argumentOfPerigee = numberField("argumentOfPerigee");
      requestBody.raan = numberField("raan");
      requestBody.meanAnomaly = numberField("meanAnomaly");
    }

    setIsSubmitting(true);
    setFeedback(null);

    try {
      const response = await authFetch(`${apiUrl}/api/satellites`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json"
        },
        body: JSON.stringify(requestBody)
      });

      if (!response.ok) {
        const responseDetails = (await response.text()).trim();
        const message = `Could not create satellite (${response.status}): ${responseDetails || response.statusText}`;
        setFeedback({ type: "error", message });
        window.alert(message);
        return;
      }

      const message = "Satellite created successfully.";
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
            <h2 className="text-lg font-bold mb-2">Create Satellite</h2>
            <p className="text-sm text-slate-400">This is where you can create a new satellite for your mission.</p>
            <form onSubmit={(event) => { event.preventDefault(); void createSatellite(event.currentTarget); }}>
              <input name="name" type="text" placeholder="Name" required className="mt-2 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200" />
              <input name="mass" type="number" step="any" placeholder="Mass" required className="mt-2 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200" />
              <input name="batteryLevel" type="number" min="1" max="100" step="any" placeholder="Battery Level (%)" required className="mt-2 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200" />
              <label className="mt-2 block text-sm">
                Launch site
                <select name="launchSite" required defaultValue="" disabled={isLoadingGroundStations || groundStations.length === 0} className="mt-1 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200">
                  <option value="" disabled>{isLoadingGroundStations ? "Loading ground stations..." : "Select a ground station"}</option>
                  {groundStations.map((station) => <option key={station.id} value={station.name}>{station.name}</option>)}
                </select>
              </label>
              {!isLoadingGroundStations && groundStations.length === 0 && (
                <p className="mt-2 text-sm text-slate-400">Create a ground station before creating a satellite.</p>
              )}
              <select
                name="orbitAltitudeType"
                value={orbitAltitudeType}
                onChange={(event) => setOrbitAltitudeType(event.target.value as OrbitAltitudeType)}
                required
                className="mt-2 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200"
              >
                <option value="LEO">LEO</option>
                <option value="MEO">MEO</option>
                <option value="GEO">GEO</option>
                <option value="ABOVE_GEO">Above GEO</option>
                <option value="CUSTOM">Custom</option>
              </select>
              {orbitAltitudeType === "CUSTOM" && (
                <label className="mt-2 block text-sm">
                  Semi-major axis (meters, greater than 6,378,137)
                  <input name="semiMajorAxis" type="number" min="6378137" step="any" required className="mt-1 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200" />
                </label>
              )}
              <select
                name="orbitPathType"
                value={orbitPathType}
                onChange={(event) => setOrbitPathType(event.target.value as OrbitPathType)}
                required
                className="mt-2 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200"
              >
                <option value="EQUATORIAL">Equatorial</option>
                <option value="INCLINED">Inclined</option>
                <option value="POLAR">Polar</option>
                <option value="SUN_SYNCHRONOUS">Sun-synchronous</option>
                <option value="HIGHLY_ELLIPTICAL">Highly elliptical</option>
                <option value="CUSTOM">Custom</option>
              </select>
              {orbitPathType === "CUSTOM" && (
                <div className="mt-2 space-y-2">
                  <label className="block text-sm">
                    Eccentricity (0 to less than 1)
                    <input name="eccentricity" type="number" min="0" max="1" step="any" required className="mt-1 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200" />
                  </label>
                  <label className="block text-sm">
                    Inclination (0 to 180 degrees)
                    <input name="inclination" type="number" min="0" max="180" step="any" required className="mt-1 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200" />
                  </label>
                  <label className="block text-sm">
                    Argument of perigee (0 to less than 360 degrees)
                    <input name="argumentOfPerigee" type="number" min="0" max="360" step="any" required className="mt-1 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200" />
                  </label>
                  <label className="block text-sm">
                    RAAN (0 to less than 360 degrees)
                    <input name="raan" type="number" min="0" max="360" step="any" required className="mt-1 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200" />
                  </label>
                  <label className="block text-sm">
                    Mean anomaly (0 to less than 360 degrees)
                    <input name="meanAnomaly" type="number" min="0" max="360" step="any" required className="mt-1 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200" />
                  </label>
                </div>
              )}
              {feedback && (
                <p role={feedback.type === "error" ? "alert" : "status"} className={`mt-3 text-sm ${feedback.type === "error" ? "text-red-400" : "text-green-400"}`}>
                  {feedback.message}
                </p>
              )}
              <div className="mt-4 flex flex-wrap justify-center gap-3">
                <button type="submit" disabled={isSubmitting || isLoadingGroundStations || groundStations.length === 0} className="px-4 py-2 bg-blue-500 hover:bg-blue-600 disabled:opacity-50 rounded text-sm font-bold tracking-wider transition-colors">
                  {isSubmitting ? "Creating..." : "Create"}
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
