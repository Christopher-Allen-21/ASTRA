import { useEffect, useState } from "react";
import { API_URL, authFetch } from "../config/api";
import { getSimulationSettingsPath } from "../utils/navigation";
import ResumeSimulationButton from "../components/ResumeSimulationButton";
import Dropdown from "../components/Dropdown";

const ORBIT_ALTITUDE_OPTIONS = [
  { value: "LEO", label: "LEO" },
  { value: "MEO", label: "MEO" },
  { value: "GEO", label: "GEO" },
  { value: "ABOVE_GEO", label: "Above GEO" },
  { value: "CUSTOM", label: "Custom" }
];

const ORBIT_PATH_OPTIONS = [
  { value: "EQUATORIAL", label: "Equatorial" },
  { value: "INCLINED", label: "Inclined" },
  { value: "POLAR", label: "Polar" },
  { value: "SUN_SYNCHRONOUS", label: "Sun-synchronous" },
  { value: "HIGHLY_ELLIPTICAL", label: "Highly elliptical" },
  { value: "CUSTOM", label: "Custom" }
];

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
    <main className="relative min-h-screen bg-slate-950 text-slate-200">
      <div className="absolute top-0 inset-x-0 h-14 z-10 bg-slate-900/80 backdrop-blur-md border-b border-slate-700 flex justify-between items-center px-6 shadow-lg">
        <div className="flex items-center gap-2 font-bold tracking-widest sm:gap-4">
          <a href={getSimulationSettingsPath()} className="rounded border border-slate-600 bg-slate-800 px-2 py-2 text-xs font-bold tracking-wider transition-colors hover:bg-slate-700 disabled:opacity-50 sm:px-4">← BACK</a>
          <span className="text-[10px] text-blue-400 sm:text-sm">ASTRA MISSION CONTROL</span>
        </div>
      </div>

      <div className="mx-auto max-w-2xl px-4 pb-8 pt-20">
        <section className="rounded-lg border border-slate-700 bg-slate-900/80 p-5 shadow-lg shadow-black/20 sm:p-6">
            <h2 className="text-lg font-bold mb-2">Create Satellite</h2>
            <p className="text-sm text-slate-400">This is where you can create a new satellite for your mission.</p>
            <form className="astra-form mt-4" onSubmit={(event) => { event.preventDefault(); void createSatellite(event.currentTarget); }}>
              <input name="name" type="text" placeholder="Name" required />
              <input name="mass" type="number" step="any" placeholder="Mass" required />
              <input name="batteryLevel" type="number" min="1" max="100" step="any" placeholder="Battery Level (%)" required />
              <label className="mt-2 block text-sm">
                Launch site
                <Dropdown
                  name="launchSite"
                  required
                  defaultValue=""
                  disabled={isLoadingGroundStations || groundStations.length === 0}
                  className="mt-2"
                  options={[
                    { value: "", label: isLoadingGroundStations ? "Loading ground stations..." : "Select a ground station", disabled: true },
                    ...groundStations.map((station) => ({ value: station.name, label: station.name }))
                  ]}
                />
              </label>
              {!isLoadingGroundStations && groundStations.length === 0 && (
                <p className="mt-2 text-sm text-slate-400">Create a ground station before creating a satellite.</p>
              )}
              <label className="mt-2 block text-sm">
                Orbit altitude
                <Dropdown
                  name="orbitAltitudeType"
                  value={orbitAltitudeType}
                  onValueChange={(next) => setOrbitAltitudeType(next as OrbitAltitudeType)}
                  required
                  className="mt-2"
                  options={ORBIT_ALTITUDE_OPTIONS}
                />
              </label>
              {orbitAltitudeType === "CUSTOM" && (
                <label className="mt-2 block text-sm">
                  Semi-major axis (meters, greater than 6,378,137)
                  <input name="semiMajorAxis" type="number" min="6378137" step="any" required />
                </label>
              )}
              <label className="mt-2 block text-sm">
                Orbit path
                <Dropdown
                  name="orbitPathType"
                  value={orbitPathType}
                  onValueChange={(next) => setOrbitPathType(next as OrbitPathType)}
                  required
                  className="mt-2"
                  options={ORBIT_PATH_OPTIONS}
                />
              </label>
              {orbitPathType === "CUSTOM" && (
                <div className="mt-2 space-y-2">
                  <label className="block text-sm">
                    Eccentricity (0 to less than 1)
                    <input name="eccentricity" type="number" min="0" max="1" step="any" required />
                  </label>
                  <label className="block text-sm">
                    Inclination (0 to 180 degrees)
                    <input name="inclination" type="number" min="0" max="180" step="any" required />
                  </label>
                  <label className="block text-sm">
                    Argument of perigee (0 to less than 360 degrees)
                    <input name="argumentOfPerigee" type="number" min="0" max="360" step="any" required />
                  </label>
                  <label className="block text-sm">
                    RAAN (0 to less than 360 degrees)
                    <input name="raan" type="number" min="0" max="360" step="any" required />
                  </label>
                  <label className="block text-sm">
                    Mean anomaly (0 to less than 360 degrees)
                    <input name="meanAnomaly" type="number" min="0" max="360" step="any" required />
                  </label>
                </div>
              )}
              {feedback && (
                <p role={feedback.type === "error" ? "alert" : "status"} className={`mt-3 text-sm ${feedback.type === "error" ? "text-red-400" : "text-green-400"}`}>
                  {feedback.message}
                </p>
              )}
              <div className="mt-4 flex flex-wrap justify-center gap-3">
                <button type="submit" disabled={isSubmitting || isLoadingGroundStations || groundStations.length === 0} className="rounded border bg-blue-900/50 border-blue-400 hover:bg-blue-500 text-blue-200 px-4 py-2 text-sm font-bold tracking-wider transition-colors disabled:opacity-50">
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
