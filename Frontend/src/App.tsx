import { useRef, useState, useEffect } from "react";
import { renderToStaticMarkup } from "react-dom/server";

import { Viewer, Entity, BillboardGraphics, ModelGraphics } from "resium";
import { Cartesian3, EasingFunction, HeadingPitchRange, SceneTransforms, Math as CesiumMath } from "cesium";
import "cesium/Build/Cesium/Widgets/widgets.css";

import { MdLocationPin } from "react-icons/md";
import PauseButton from "./components/pause-button";

// Helper function to format milliseconds into HH:MM:SS
function formatDuration(ms: number) {
  if (ms < 0) return "00:00:00";
  const totalSeconds = Math.floor(ms / 1000);
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  return `${hours.toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}`;
}

function App() {
  const apiUrl = import.meta.env.VITE_API_URL || "http://192.168.1.155:4002";

  const [isPaused, setIsPaused] = useState(false);
  const [cesiumViewer, setCesiumViewer] = useState<any>(null);
  const [selectedFeature, setSelectedFeature] = useState<any>(null);
  
  const [satelliteData, setSatelliteData] = useState<any[]>([]);
  const [selectedSatelliteId, setSelectedSatelliteId] = useState<any>(null);

  const [groundStationData, setGroundStationData] = useState<any[]>([]);
  const [selectedGroundStationId, setSelectedGroundStationId] = useState<any>(null);

  const [solarPanelsDeployed, setSolarPanelsDeployed] = useState(false);
  const [payloadDeployed, setPayloadDeployed] = useState(true);

  const [upcomingWindows, setUpcomingWindows] = useState<any[]>([]);
  const [currentTime, setCurrentTime] = useState(new Date());

  const popupRef = useRef<HTMLDivElement | null>(null);

  const JSCPin = `data:image/svg+xml,${encodeURIComponent(renderToStaticMarkup(<MdLocationPin color="#00c950" />))}`;


  function handleSwitchSatellite(id: number) {
    setSelectedSatelliteId(id);

    const selectedSat = satelliteData.find(sat => sat.id === id);

    if (selectedSat) {
      setPayloadDeployed(selectedSat.payloadDeployed);
      setSolarPanelsDeployed(selectedSat.solarPanelsDeployed);
    }

  }

  function handleSwitchGroundStation(id: number) {
    setSelectedGroundStationId(id);
  }

  // Get satellite data from the API
  useEffect(() => {
    fetch(apiUrl + "/api/satellites")
      .then((response) => response.json())
      .then((data) => {
        setSatelliteData(data);

        if (data.length > 0) {
          setSelectedSatelliteId(data[0].id);
          setSolarPanelsDeployed(data[0].solarPanelsDeployed); 
          setPayloadDeployed(data[0].payloadDeployed);
        }

        console.log(data);
      })
      .catch((error) => {
        console.error("Error fetching satellite data:", error);
      });
  }, []);
  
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
  }, []);

  // Fetch Upcoming Windows for the Selected Ground Station (Polling every 10s)
  useEffect(() => {
    if (!selectedGroundStationId) return;

    const fetchWindows = () => {
      fetch(`${apiUrl}/api/ground-stations/${selectedGroundStationId}/upcoming-windows`)
        .then(response => response.json())
        .then(data => setUpcomingWindows(data))
        .catch(error => console.error("Error fetching upcoming windows:", error));
    };

    fetchWindows();
    const interval = setInterval(fetchWindows, 10000); 
    return () => clearInterval(interval);
  }, [apiUrl, selectedGroundStationId]);

  // 1-Second tick to drive the real-time UI countdown timer
  useEffect(() => {
    const interval = setInterval(() => setCurrentTime(new Date()), 1000);
    return () => clearInterval(interval);
  }, []); 

  const toggleSolarPanels = async () => {
    console.log("Toggling solar panels...");
    
    const response = await fetch(apiUrl + `/api/satellites/${satelliteData[0]?.id}/commands/toggle-solar-panels`, {
      method: "PUT",
      headers: {
        'content-type': 'application/json'
      }
    });
    
    if (!response.ok) {
      console.error("Failed to toggle solar panels:", response.statusText);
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
      
      const response = await fetch(apiUrl + `/api/satellites/${satelliteData[0]?.id}/commands/deploy-payload`, {
        method: "PUT",
        headers: {
          'content-type': 'application/json'
        }
      });
      
      if (!response.ok) {
        console.error("Failed to release payload:", response.statusText);
      } else {
        const data = await response.json();
        console.log("Payload released successfully.", data);
        setPayloadDeployed(true);
      }
  };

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

  // CALCULATE ACTIVE COMMUNICATIONS LOGIC FOR UI
  let commStatus = 'none';
  let commTime = '';

  if (selectedSatelliteId && upcomingWindows.length > 0) {
    const satWindows = upcomingWindows
      .filter((sat) => sat.satelliteId === selectedSatelliteId)
      .map((sat) => ({
        start: new Date(sat.startTime).getTime(),
        end: new Date(sat.endTime).getTime()
      }))
      .sort((a, b) => a.start - b.start);

    const now = currentTime.getTime();
    
    // Find a window where we are currently between the start and end time
    const activeWindow = satWindows.find(sat => now >= sat.start && now <= sat.end);

    if (activeWindow) {
      commStatus = 'active';
      commTime = formatDuration(activeWindow.end - now);
    } else {
      // If none active, find the next one in the future
      const nextWindow = satWindows.find(sat => sat.start > now);
      if (nextWindow) {
        commStatus = 'upcoming';
        commTime = formatDuration(nextWindow.start - now);
      }
    }
  }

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
              key={satellite.id || `satellite-${index}`}
              id={satellite.id || `satellite-${index}`}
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
              key={station.id || `ground-station-${index}`}
              id={station.id || `ground-station-${index}`}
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
      <div className="absolute top-20 left-4 bottom-10 w-100 z-10 bg-slate-900/80 backdrop-blur-md border border-slate-700 rounded-lg p-5 shadow-lg flex flex-col gap-6">
        
        {/* ASSETS SECTION */}
        <div>
          <div className="flex justify-between border-b border-slate-700 pb-2 mb-3">
            <h2 className="text-xs font-bold tracking-widest text-slate-400">ASSETS</h2>
            <div className="flex items-center gap-2">
              {commStatus === 'active' && (
                <>
                  <div className="w-2.5 h-2.5 rounded-full bg-green-500 shadow-[0_0_8px_rgba(34,197,94,0.8)] animate-pulse"></div>
                  <span className="text-green-400 text-xs font-mono">{commTime}</span>
                </>
              )}
              {commStatus === 'upcoming' && (
                <>
                  <div className="w-2.5 h-2.5 rounded-full bg-red-500 shadow-[0_0_8px_rgba(239,68,68,0.8)]"></div>
                  <span className="text-red-400 text-xs font-mono">T- {commTime}</span>
                </>
              )}
              {commStatus === 'none' && (
                <p>no data</p>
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
                    <span>{activeData.velocity.toFixed(2)} km/s</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">ALTITUDE:</span>
                    <span>{activeData.altitude.toFixed(2)} km</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">LATITUDE:</span>
                    <span>{activeData.latitude.toFixed(4)}°</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">LONGITUDE:</span>
                    <span>{activeData.longitude.toFixed(4)}°</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">TEMPERATURE:</span>
                    <span className="text-green-400">{activeData.temperature} °C</span>
                  </div>

                  <div className="flex items-center gap-3 w-full">
                    <span className="text-slate-400 font-medium">BATTERY:</span>
                    <div className="relative flex-1 bg-slate-800 rounded-full h-5 overflow-hidden">                      
                      <div className="bg-green-400 h-full rounded-full" style={{ width: activeData.batteryLevel + '%' }}></div>
                      <span className="absolute inset-0 flex items-center justify-center text-xs font-bold text-white drop-shadow-md">{activeData.batteryLevel}%</span>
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
