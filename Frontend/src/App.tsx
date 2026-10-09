import { useRef, useState, useEffect } from "react";
import { renderToStaticMarkup } from "react-dom/server";

import { Viewer, Entity, BillboardGraphics, ModelGraphics } from "resium";
import { Cartesian3, EasingFunction, HeadingPitchRange, SceneTransforms, Math as CesiumMath } from "cesium";
import "cesium/Build/Cesium/Widgets/widgets.css";

import { MdLocationPin } from "react-icons/md";
import PauseButton from "./components/pause-button";

function App() {
  const apiUrl = import.meta.env.VITE_API_URL || "https://astra.brandonpyle.com";
  const wsUrl = import.meta.env.VITE_WS_URL || "wss://astra-backend.brandonpyle.com/ws/telemetry";

  const [simulationSpeed, setSimulationSpeed] = useState<number | null>(null);
  const [speedPending, setSpeedPending] = useState(false);
  const [speedError, setSpeedError] = useState("");
  const speedRequestPending = useRef(false);

  const [isPaused, setIsPaused] = useState(false);
  const [cesiumViewer, setCesiumViewer] = useState<any>(null);
  const [selectedFeature, setSelectedFeature] = useState<any>(null);
  
  const [satelliteData, setSatelliteData] = useState<any[]>([]);
  const [selectedSatelliteId, setSelectedSatelliteId] = useState<any>(null);

  const [groundStationData, setGroundStationData] = useState<any[]>([]);
  const [selectedGroundStationId, setSelectedGroundStationId] = useState<any>(null);

  const [contactStatus, setContactStatus] = useState<{
    simulationTime?: string;
    currentlyVisible: boolean;
    nextLos: string | null;
    nextAos: string | null;
  } | null>(null);
  const contactReceivedAt = useRef(Date.now());
  const [timeLeft, setTimeLeft] = useState('');
  const [isFetching, setIsFetching] = useState(false);

  const [solarPanelsDeployed, setSolarPanelsDeployed] = useState(false);
  const [payloadDeployed, setPayloadDeployed] = useState(true);

  const popupRef = useRef<HTMLDivElement | null>(null);

  const JSCPin = `data:image/svg+xml,${encodeURIComponent(renderToStaticMarkup(<MdLocationPin color="#00c950" />))}`;

  // Get fresh data whenever the satellite is switched
  function handleSwitchSatellite(id: number) {
    setSelectedSatelliteId(id);

    const selectedSat = satelliteData.find(sat => sat.id === id);

    if (selectedSat) {
      setPayloadDeployed(selectedSat.payloadDeployed);
      setSolarPanelsDeployed(selectedSat.solarPanelsDeployed);
      fetchStatus();
    }
  }

  // Get fresh data whenever the ground station is switched
  function handleSwitchGroundStation(id: number) {
    setSelectedGroundStationId(id);
    fetchStatus();
  }

  // Connect to WebSocket for live satellite telemetry
  useEffect(() => {
    const ws = new WebSocket(wsUrl);

    ws.onopen = () => {
      console.log("Connected to telemetry WebSocket");
    };

    ws.onmessage = (event) => {
      try {
        const parsedData = JSON.parse(event.data);

        // Check for the specific orbital.telemetry payload structure
        if (parsedData.type === "orbital.telemetry" && Array.isArray(parsedData.satellites)) {
          
          if (!speedRequestPending.current && [1, 2, 10].includes(parsedData.speedMultiplier)) {
            setSimulationSpeed(parsedData.speedMultiplier);
          }
          
          // Sort by ID to ensure the button list order never changes
          const data = parsedData.satellites.sort((a: any, b: any) => a.id - b.id);
          
          setSatelliteData(data);

          // Initialize defaults only if a satellite hasn't been selected yet
          setSelectedSatelliteId((prevId: any) => {
            if (!prevId && data.length > 0) {
              setSolarPanelsDeployed(data[0].solarPanelsDeployed);
              setPayloadDeployed(data[0].payloadDeployed);
              return data[0].id;
            }
            return prevId;
          });
        } else {
          console.warn("Unexpected WebSocket payload format:", parsedData);
        }
      } catch (error) {
        console.error("Error parsing telemetry WebSocket data:", error);
      }
    };

    ws.onerror = (error) => {
      console.error("WebSocket error:", error);
    };

    ws.onclose = () => {
      console.log("Disconnected from telemetry WebSocket");
    };

    return () => {
      ws.close();
    };
  }, [wsUrl]);
  
  // Get ground station data from the API
  useEffect(() => {
    fetch(apiUrl + "/api/ground-stations")
      .then((response) => response.json())
      .then((data) => {
        setGroundStationData(data);

        if (data.length > 0) {
          setSelectedGroundStationId(data[0].id);
        }

        console.log(data);
      })
      .catch((error) => {
        console.error("Error fetching ground station data:", error);
      });
  }, [apiUrl]);

  // Calculate the countdown timer for the next LOS or AOS based on the current contact status
  useEffect(() => {
      if (!contactStatus) return;

      // Check if we are counting down to the next LOS or AOS
      const targetTimeStr = contactStatus.currentlyVisible ? contactStatus.nextLos : contactStatus.nextAos;
      
      if (!targetTimeStr) {
          setTimeLeft("No upcoming passes scheduled");
          return;
      }

      const targetTime = new Date(targetTimeStr).getTime();

      const calculateTimeLeft = () => {
          const now = contactStatus.simulationTime
            ? new Date(contactStatus.simulationTime).getTime() + (Date.now() - contactReceivedAt.current) * (simulationSpeed ?? 1)
            : Date.now();
          const difference = targetTime - now;

          if (difference <= 0) {
              // When time is up, fetch the new status from the backend.
              fetchStatus(); 
              return "00:00:00";
          }

          // Math to format HH:MM:SS
          const hours = Math.floor(difference / (1000 * 60 * 60)).toString().padStart(2, '0');
          const minutes = Math.floor((difference % (1000 * 60 * 60)) / (1000 * 60)).toString().padStart(2, '0');
          const seconds = Math.floor((difference % (1000 * 60)) / 1000).toString().padStart(2, '0');

          return `${hours}:${minutes}:${seconds}`;
      };

      // Run the calculation immediately, then every 1 second
      setTimeLeft(calculateTimeLeft());
      const timer = setInterval(() => {
          setTimeLeft(calculateTimeLeft());
      }, 1000);

      // Clear the timer when component unmounts or status changes
      return () => clearInterval(timer);
  }, [contactStatus, simulationSpeed]);

  // Effect to handle selected entity changes and update the popup position
  useEffect(() => {
    if (!cesiumViewer) return;

    const onSelectedEntityChanged = (entity: any) => {
      if (entity && entity.position) {
        setSelectedFeature({
          name: entity.name,
          description: entity.description ? entity.description.getValue(cesiumViewer.clock.currentTime) : ""
        });

        cesiumViewer.flyTo(entity, {
          duration: 3,
          easingFunction: EasingFunction.QUADRATIC_IN,
          offset: new HeadingPitchRange(0, CesiumMath.toRadians(-45), 900000)
        });
      } else {
        setSelectedFeature(null);
      }
    };

    cesiumViewer.selectedEntityChanged.addEventListener(onSelectedEntityChanged);

    const onPreRender = () => {
      if (cesiumViewer.selectedEntity && popupRef.current) {
        const position = cesiumViewer.selectedEntity.position.getValue(cesiumViewer.clock.currentTime);

        if (position) {
          const canvasPosition = SceneTransforms.worldToWindowCoordinates(cesiumViewer.scene, position);

          if (canvasPosition) {
            popupRef.current.style.display = 'block';
            popupRef.current.style.left = `${canvasPosition.x}px`;
            popupRef.current.style.top = `${canvasPosition.y - 20}px`;
          } else {
            popupRef.current.style.display = 'none';
          }
        }
      }
    };

    cesiumViewer.scene.preRender.addEventListener(onPreRender);

    return () => {
      cesiumViewer.selectedEntityChanged.removeEventListener(onSelectedEntityChanged);
      cesiumViewer.scene.preRender.removeEventListener(onPreRender);
    };
  }, [cesiumViewer]);

  useEffect(() => {
    let active = true;

    fetch(apiUrl + "/api/simulation/speed")
      .then(response => {
        if (!response.ok) throw new Error("Unable to load simulation speed");
        return response.json();
      })
      .then(data => { if (active) setSimulationSpeed(data.speedMultiplier); })
      .catch(error => { if (active) setSpeedError(error.message); });
    
      return () => { active = false; };
  }, [apiUrl]);

  const changeSimulationSpeed = async (multiplier: number) => {
    speedRequestPending.current = true;
    setSpeedPending(true);
    setSpeedError("");

    try {
      const response = await fetch(apiUrl + "/api/simulation/speed", {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ speedMultiplier: multiplier })
      });

      if (!response.ok) throw new Error("Unable to change simulation speed");
      
      const data = await response.json();
      setSimulationSpeed(data.speedMultiplier);
    } 
    catch (error) {
      setSpeedError(error instanceof Error ? error.message : "Unable to change simulation speed");
    } 
    finally {
      speedRequestPending.current = false;
      setSpeedPending(false);
    }
  };

  useEffect(() => {
    if (!cesiumViewer || selectedSatelliteId == null) return;

    const satelliteEntity = cesiumViewer.entities.getById(`satellite-${selectedSatelliteId}`);
    if (satelliteEntity && cesiumViewer.selectedEntity !== satelliteEntity) {
      cesiumViewer.selectedEntity = satelliteEntity;
    }
  }, [cesiumViewer, selectedSatelliteId]);

  // Fetch initial status once both IDs are loaded, and refetch if they change
  useEffect(() => {
    if (selectedSatelliteId && selectedGroundStationId) {
      fetchStatus();
    }
  }, [selectedSatelliteId, selectedGroundStationId, simulationSpeed]);

  // Fetch the contact status
  const fetchStatus = async () => {
      console.log("Fetching contact status...");
      setIsFetching(true);
      try {
          const res = await fetch(apiUrl + `/api/contacts/status?satelliteId=${selectedSatelliteId}&groundStationId=${selectedGroundStationId}`);
          if (res.ok) {
              const data = await res.json();
              console.log("Fetched contact status:", data);
              contactReceivedAt.current = Date.now();
              setContactStatus(data);
          }
      } catch (error) {
          console.error("Failed to fetch contact status", error);
      }
      setIsFetching(false);
  };

  const toggleSolarPanels = async () => {
    console.log("Toggling solar panels...");
    
    const response = await fetch(apiUrl + `/api/satellites/${selectedSatelliteId}/commands/toggle-solar-panels?groundStationId=${selectedGroundStationId}`, {
      method: "PUT",
      headers: {
        'content-type': 'application/json'
      }
    });
    
    if (!response.ok) {
      alert(await response.text())
      console.error("Failed to toggle solar panels:", response.statusText, await response.text());
    } else {
      const data = await response.json();
      if (solarPanelsDeployed) {
        console.log("Solar panels retracted successfully.", data);
      } else {
        console.log("Solar panels deployed successfully.", data);
      }
      setSolarPanelsDeployed(!solarPanelsDeployed);
    }
  };

  const releasePayload = async () => {
    if (payloadDeployed) {
      console.warn("Payload has already been released.");
      return;
    }
    console.log("Releasing payload...");
    
    const response = await fetch(apiUrl + `/api/satellites/${selectedSatelliteId}/commands/deploy-payload?groundStationId=${selectedGroundStationId}`, {
      method: "PUT",
      headers: {
        'content-type': 'application/json'
      }
    });
    
    if (!response.ok) {
      alert(await response.text())
      console.error("Failed to release payload:", response.statusText, await response.text());
    } else {
      const data = await response.json();
      console.log("Payload released successfully.", data);
      setPayloadDeployed(true);
    }
  };

  return (
    <div className="relative w-screen h-screen overflow-hidden bg-black text-slate-200 font-sans">
      
      {/* PIN INFO POPUP */}
      {selectedFeature && (
        <div
          ref={popupRef}
          className="absolute z-50 pointer-events-none transform -translate-x-1/2 -translate-y-full"
          style={{ display: 'none' }} // Controlled by the preRender loop
        >
          <div className="bg-slate-900/90 backdrop-blur-md border border-slate-700 rounded-lg p-4 shadow-xl shadow-black/50 min-w-55">
            <h3 className="text-xs font-bold tracking-widest text-blue-400 border-b border-slate-700 pb-2 mb-2">
              {selectedFeature.name.toUpperCase()}
            </h3>
            <p className="text-sm text-slate-300 font-mono">
              {selectedFeature.description}
            </p>
          </div>
          <div className="w-0 h-0 border-l-8 border-r-8 border-t-8 border-l-transparent border-r-transparent border-t-slate-700 absolute left-1/2 -translate-x-1/2"></div>
        </div>
      )}

      {/* CESIUM OBJECTS */}
      <div className="absolute inset-0 z-0">
        <Viewer 
          full
          // Callback Ref to safely grab the viewer element once Resium mounts it
          ref={(e) => {
            if (e?.cesiumElement && cesiumViewer !== e.cesiumElement) {
              setCesiumViewer(e.cesiumElement);
            }
          }}
          timeline={false} 
          animation={false} 
          baseLayerPicker={false} 
          fullscreenButton={false} 
          geocoder={false} 
          homeButton={false} 
          infoBox={false} 
          sceneModePicker={false} 
          selectionIndicator={false} 
          navigationHelpButton={false} 
        >
          {/* SATELLITES */}
          {satelliteData.map((satellite, index) => (
            <Entity
              key={`satellite-${satellite.id ?? index}`}
              id={`satellite-${satellite.id ?? index}`}
              position={Cartesian3.fromDegrees(satellite.longitude, satellite.latitude, satellite.altitude)}
              name={satellite.name || `Satellite ${index + 1}`}
              description={`${"A satellite in "}${satellite.orbitAltitudeType}${" orbit on an "}${satellite.orbitPathType}${" path"}`}
            >
              <ModelGraphics
                uri="/3D Models/AcrimSAT-A.glb"
                minimumPixelSize={64}
                maximumScale={100000}
                scale={2000}
              />
            </Entity>
          ))}

          {/* GROUND STATIONS */}
          {groundStationData.map((station, index) => (
            <Entity
              key={`ground-station-${station.id ?? index}`}
              id={`ground-station-${station.id ?? index}`}
              position={Cartesian3.fromDegrees(station.longitude, station.latitude, station.altitude)}
              name={station.name || `Ground Station ${index + 1}`}
              description={station.description || "A ground station"}
            >
                <BillboardGraphics
                  image={JSCPin}
                  width={20}
                  height={20}
                />
            </Entity>
          ))}
        </Viewer>
      </div>

      {/* HEADER */}
      <div className="absolute top-0 inset-x-0 h-14 z-10 bg-slate-900/80 backdrop-blur-md border-b border-slate-700 flex justify-between items-center px-6 shadow-lg">
        <div className="flex items-center gap-4 text-sm font-bold tracking-widest">
          <span className="text-blue-400">ASTRA MISSION CONTROL</span>
        </div>
        
        {/* COMMAND & CONTROL PANEL */}
          <div className="flex items-center gap-4">
            <button onClick={toggleSolarPanels} className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider">TOGGLE SOLAR PANELS</button>
            <button onClick={releasePayload} className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider">RELEASE PAYLOAD</button>
            <button className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider">IMPLEMENT BURN</button>
            <button className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider">DIVERT POWER</button>
            <button className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider">DIVERT POWER</button>
            <PauseButton isPaused={isPaused} onToggle={(next) => setIsPaused(next)} className="px-3 py-1 rounded-full border bg-slate-800 border-slate-600 hover:bg-slate-700" />
          </div>
      </div>

      {/* TELEMETRY DASHBOARD */}
      <div className="absolute top-20 left-4 bottom-10 w-100 z-10 bg-slate-900/80 backdrop-blur-md border border-slate-700 rounded-lg p-5 shadow-lg flex flex-col gap-6 overflow-y-auto overflow-x-hidden overscroll-contain [&>div]:shrink-0">
        
        <div>
          <h2 className="text-xs font-bold tracking-widest text-slate-400 mb-3">SIMULATION SPEED</h2>
          <div className="flex gap-2" role="group" aria-label="Simulation speed">
            {[1, 2, 10].map(multiplier => (
              <button key={multiplier} aria-pressed={simulationSpeed === multiplier}
                disabled={speedPending} onClick={() => changeSimulationSpeed(multiplier)}
                className={`px-4 py-2 border rounded text-sm disabled:opacity-50 ${simulationSpeed === multiplier ? "bg-blue-900/50 border-blue-400" : "bg-slate-800 border-slate-600"}`}>
                {multiplier}×
              </button>
            ))}
          </div>
          {speedPending && <p className="text-xs mt-2" role="status">Updating speed…</p>}
          {speedError && <p className="text-xs text-red-400 mt-2" role="alert">{speedError}</p>}
        </div>

        {/* ASSETS SECTION */}
        <div>
          <div className="flex justify-between border-b border-slate-700 pb-2 mb-3">
            <h2 className="text-xs font-bold tracking-widest text-slate-400">ASSETS</h2>
            <div className="flex items-center gap-2">
              {!isFetching && contactStatus?.currentlyVisible === true && (
                <>
                  <div className="w-2.5 h-2.5 rounded-full bg-green-500 shadow-[0_0_8px_rgba(34,197,94,0.8)] animate-pulse"></div>
                  <span className="text-green-400 text-xs font-mono">{timeLeft}</span>
                </>
              )}
              {!isFetching && contactStatus?.currentlyVisible === false && (
                <>
                  <div className="w-2.5 h-2.5 rounded-full bg-red-500 shadow-[0_0_8px_rgba(239,68,68,0.8)]"></div>
                  <span className="text-red-400 text-xs font-mono">T- {timeLeft}</span>
                </>
              )}
            </div>
          </div>
          <div className="grid grid-cols-2 gap-8">
            {/* Ground Stations */}
            <div className="flex flex-col gap-4">
              {groundStationData.map((data, index) => {
                const isActive  = selectedGroundStationId === data.id;
                return (
                  <button
                    onClick={() => handleSwitchGroundStation(data.id)}
                    key={`gs-${index}`}
                    className={`w-full px-4 py-2 border cursor-pointer transition-colors rounded text-xs font-bold tracking-wider text-center ${
                      isActive
                        ? "bg-blue-900/50 border-blue-400 text-blue-200"
                        : "bg-slate-800 border-slate-600 hover:bg-slate-700"
                    }`}
                  >
                    {data.name}
                  </button>
                )
              })}
            </div>

            {/* Satellites */}
            <div className="flex flex-col gap-4">
              {satelliteData.map((data, index) => {
                const isActive  = selectedSatelliteId === data.id;

                return (
                  <button
                    onClick={() => handleSwitchSatellite(data.id)}
                    key={`sat-${index}`}
                    className={`w-full px-4 py-2 border cursor-pointer transition-colors rounded text-xs font-bold tracking-wider text-center ${
                      isActive 
                        ? "bg-blue-900/50 border-blue-400 text-blue-200"
                        : "bg-slate-800 border-slate-600 hover:bg-slate-700"
                    }`}
                    >
                      {data.name}
                    </button>
                )
              })}
            </div>
          </div>
        </div>

        {/* LIVE TELEMETRY SECTION */}
        <div className="pointer-events-none">
          <h2 className="text-xs font-bold tracking-widest text-slate-400 border-b border-slate-700 pb-2 mb-3">LIVE TELEMETRY</h2>
            {(() => {
              const activeData = satelliteData.find(s => s.id === selectedSatelliteId);

              if (!activeData) {
                return <div className="text-xs text-slate-500 italic mt-4">No satellite selected...</div>;
              }

              return (
                <div className="flex flex-col gap-2 font-mono text-sm">
                  <div className="flex justify-between">
                    <span className="text-slate-400">VELOCITY:</span>
                    <span>{activeData.velocity?.toFixed(2) ?? 0} km/s</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">ALTITUDE:</span>
                    <span>{activeData.altitude?.toFixed(2) ?? 0} km</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">LATITUDE:</span>
                    <span>{activeData.latitude?.toFixed(4) ?? 0}°</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">LONGITUDE:</span>
                    <span>{activeData.longitude?.toFixed(4) ?? 0}°</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">TEMPERATURE:</span>
                    <span className="text-green-400">{activeData.temperature ?? 0} °C</span>
                  </div>

                  <div className="flex items-center gap-3 w-full">
                    <span className="text-slate-400 font-medium">BATTERY:</span>
                    <div className="relative flex-1 bg-slate-800 rounded-full h-5 overflow-hidden">                      
                      <div className="bg-green-400 h-full rounded-full" style={{ width: (activeData.batteryLevel ?? 0) + '%' }}></div>
                      <span className="absolute inset-0 flex items-center justify-center text-xs font-bold text-white drop-shadow-md">{activeData.batteryLevel ?? 0}%</span>
                    </div>
                  </div>

                  <div className="flex items-center gap-3 w-full">
                    <span className="text-slate-400 font-medium">FUEL:</span>
                    <div className="relative flex-1 bg-slate-800 rounded-full h-5 overflow-hidden">                      
                      <div className="bg-green-400 h-full rounded-full" style={{ width: '95%' }}></div>
                      <span className="absolute inset-0 flex items-center justify-center text-xs font-bold text-white drop-shadow-md">95%</span>
                    </div>
                  </div>
                </div>
              );
            })()}
        </div>

        {/* DIAGNOSTICS SECTION */}
        <div className="pointer-events-none">
          <h2 className="text-xs font-bold tracking-widest text-slate-400 border-b border-slate-700 pb-2 mb-3">DIAGNOSTICS</h2>
          <ul className="flex flex-col gap-2 font-mono text-xs text-slate-300">
            <li>&gt; Solar Array: <span id="solar-panel-status" className={solarPanelsDeployed ? "text-green-400" : "text-yellow-400"}>{solarPanelsDeployed ? "DEPLOYED" : "RETRACTED"}</span></li>
            <li>&gt; Payload: <span className={payloadDeployed ? "text-green-400" : "text-yellow-400"}>{payloadDeployed ? "RELEASED" : "SECURED"}</span></li>
          </ul>
        </div>

      </div>
    </div>
  );
}

export default App;
