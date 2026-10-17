import { useState } from "react";

export default function CreateGroundStation() {
  const apiUrl = import.meta.env.VITE_API_URL || "https://astra-backend.brandonpyle.com";
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [feedback, setFeedback] = useState<{ type: "success" | "error"; message: string } | null>(null);

  async function createGroundStation(form: HTMLFormElement) {
    const formData = new FormData(form);
    const numberField = (name: string) => Number(formData.get(name));

    setIsSubmitting(true);
    setFeedback(null);

    try {
      const response = await fetch(`${apiUrl}/api/ground-stations`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          altitude: numberField("altitude"),
          argumentOfPerigee: numberField("argumentOfPerigee"),
          batteryLevel: numberField("batteryLevel"),
          eccentricity: numberField("eccentricity"),
          inclination: numberField("inclination"),
          latitude: numberField("latitude"),
          longitude: numberField("longitude"),
          mass: numberField("mass"),
          meanAnomaly: numberField("meanAnomaly"),
          name: formData.get("name"),
          orbitAltitudeType: formData.get("orbitAltitudeType"),
          orbitPathType: formData.get("orbitPathType"),
          payloadDeployed: formData.has("payloadDeployed"),
          raan: numberField("raan"),
          semiMajorAxis: numberField("semiMajorAxis"),
          solarPanelsDeployed: formData.has("solarPanelsDeployed"),
          temperature: numberField("temperature"),
          velocity: numberField("velocity")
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
    <main className="min-h-screen bg-slate-950 text-slate-200">
      <div className="absolute top-0 inset-x-0 h-14 z-10 bg-slate-900/80 backdrop-blur-md border-b border-slate-700 flex justify-between items-center px-6 shadow-lg">
        <div className="flex items-center gap-4 text-sm font-bold tracking-widest">
          <span className="text-blue-400">ASTRA MISSION CONTROL</span>
        </div>

        <div className="flex items-center gap-4">
          <a href="/" className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider text-center">BACK</a>
        </div>
      </div>

      <div className="mx-auto max-w-2xl pt-14">
        <ul className="flex flex-col p-6">
          <li className="bg-slate-800 border border-slate-700 rounded p-4">
            <h2 className="text-lg font-bold mb-2">Create Ground Station</h2>
            <p className="text-sm text-slate-400">This is where you can create a new ground station for your mission.</p>
            <form onSubmit={(event) => { event.preventDefault(); void createGroundStation(event.currentTarget); }}>
              <input name="name" type="text" placeholder="Name" required className="mt-2 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200" />
              <input name="latitude" type="number" step="any" placeholder="Latitude" required className="mt-2 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200" />
              <input name="longitude" type="number" step="any" placeholder="Longitude" required className="mt-2 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200" />
              <input name="altitude" type="number" step="any" placeholder="Altitude" required className="mt-2 p-2 w-full rounded bg-slate-700 border border-slate-600 text-slate-200" />
              {feedback && (
                <p role={feedback.type === "error" ? "alert" : "status"} className={`mt-3 text-sm ${feedback.type === "error" ? "text-red-400" : "text-green-400"}`}>
                  {feedback.message}
                </p>
              )}
              <button type="submit" disabled={isSubmitting} className="mt-4 px-4 py-2 bg-blue-500 hover:bg-blue-600 disabled:opacity-50 rounded text-sm font-bold tracking-wider transition-colors">
                {isSubmitting ? "Creating..." : "Create"}
              </button>
            </form>
          </li>
        </ul>
      </div>
    </main>
  );
}
