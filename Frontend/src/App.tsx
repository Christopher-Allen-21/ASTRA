import { useRef, useState, useEffect } from "react";
import { renderToStaticMarkup } from "react-dom/server";

import { Viewer, Entity, BillboardGraphics, ModelGraphics } from "resium";
import { Cartesian3, EasingFunction, HeadingPitchRange, SceneTransforms, Math as CesiumMath } from "cesium";
import "cesium/Build/Cesium/Widgets/widgets.css";

import { MdLocationPin } from "react-icons/md";
import PauseButton from "./components/pause-button";

function App() {
  const apiUrl = import.meta.env.VITE_API_URL || "http://localhost:4002";

  const [isPaused, setIsPaused] = useState(false);
  const [cesiumViewer, setCesiumViewer] = useState<any>(null);
  const [selectedFeature, setSelectedFeature] = useState<any>(null);
  const [satelliteData, setSatelliteData] = useState<any[]>([]);
  const [groundStationData, setGroundStationData] = useState<any[]>([]);
  const [solarPanelDeployed, setSolarPanelDeployed] = useState(false);
  const [payloadSecured, setPayloadSecured] = useState(true);

  const popupRef = useRef<HTMLDivElement | null>(null);

  // const satellitePos = satelliteData?.[0]
  //   ? Cartesian3.fromDegrees(satelliteData[0].longitude, satelliteData[0].latitude, satelliteData[0].altitude)
  //   : Cartesian3.fromDegrees(0, 0, 0);

  // const johnsonSpaceCenterPos = johnsonSpaceCenterData?.[0]
  //   ? Cartesian3.fromDegrees(johnsonSpaceCenterData[0].longitude, johnsonSpaceCenterData[0].latitude, johnsonSpaceCenterData[0].altitude)
  //   : Cartesian3.fromDegrees(0, 0, 0);
  const JSCPin = `data:image/svg+xml,${encodeURIComponent(renderToStaticMarkup(<MdLocationPin color="#00c950" />))}`;

  // Get satellite data from the API
  useEffect(() => {
    fetch(apiUrl + "/api/satellites")
      .then((response) => response.json())
      .then((data) => {
        setSatelliteData(data);
        setSolarPanelDeployed(data[0].solarPanelsDeployed); 
        setPayloadSecured(data[0].payloadSecured);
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
        console.log(data);
      })
      .catch((error) => {
        console.error("Error fetching ground station data:", error);
      });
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
      if (solarPanelDeployed) {
        console.log("Solar panels retracted successfully.", data);
      } else {
        console.log("Solar panels deployed successfully.", data);
      }
      setSolarPanelDeployed(!solarPanelDeployed);
    }

  };

    const deployPayload = async () => {
      if (!payloadSecured) {
        console.warn("Payload is already deployed.");
        return;
      }
      console.log("Deploying payload...");
      
      const response = await fetch(apiUrl + `/api/satellites/${satelliteData[0]?.id}/commands/deploy-payload`, {
        method: "PUT",
        headers: {
          'content-type': 'application/json'
        }
      });
      
      if (!response.ok) {
        console.error("Failed to deploy payload:", response.statusText);
      } else {
        const data = await response.json();
        console.log("Payload deployed successfully.", data);
        setPayloadSecured(false);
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
  }, [cesiumViewer]); // This ensures the effect runs the moment cesiumViewer is populated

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
        <div className="flex items-center gap-6">
          <span className="font-bold text-slate-300 px-3 py-1 bg-slate-800 rounded-full border border-slate-600 cursor-pointer hover:bg-slate-700">SCENARIO: LEO-01</span>
          <PauseButton isPaused={isPaused} onToggle={(next) => setIsPaused(next)} className="px-3 py-1 rounded-full border bg-slate-800 border-slate-600 hover:bg-slate-700" />
        </div>
      </div>

      {/* TELEMETRY DASHBOARD */}
      <div className="absolute top-20 left-4 bottom-24 w-80 z-10 bg-slate-900/80 backdrop-blur-md border border-slate-700 rounded-lg p-5 shadow-lg flex flex-col gap-6 pointer-events-none">
        
        {/* COMMUNICATION STATUS SECTION */}
        <div>
          <h2 className="text-xs font-bold tracking-widest text-slate-400 border-b border-slate-700 pb-2 mb-3">COMMUNICATION STATUS</h2>
          <div className="flex flex-col gap-3">
            {/* Comms Status Indicator */}
            <div className="flex items-center justify-center gap-2 border border-green-500/50 bg-green-500/10 px-4 py-2 rounded-full w-full">
              <div className="w-2 h-2 rounded-full bg-green-500 animate-pulse"></div>
              <span className="text-green-400 font-mono text-sm font-bold">IN CONTACT</span>
            </div>
            {/* Time Until Next Contact / Time Until Contact is Lost */}
            <div className="flex justify-between items-center text-sm mt-1">
              <span className="text-slate-400">Time until next contact:</span>
              <span className="font-mono">5 min</span>
            </div>
          </div>
        </div>

        {/* LIVE TELEMETRY SECTION */}
        <div>
          <h2 className="text-xs font-bold tracking-widest text-slate-400 border-b border-slate-700 pb-2 mb-3">LIVE TELEMETRY</h2>
            {satelliteData.map((data) => {
              return (
                <div className="flex flex-col gap-2 font-mono text-sm">
                  <div className="flex justify-between">
                    <span className="text-slate-400">VELOCITY:</span>
                    <span>{data.velocity.toFixed(2)} km/s</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">ALTITUDE:</span>
                    <span>{data.altitude.toFixed(2)} km</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">LATITUDE:</span>
                    <span>{data.latitude.toFixed(4)}°</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">LONGITUDE:</span>
                    <span>{data.longitude.toFixed(4)}°</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">TEMPERATURE:</span>
                    <span className="text-green-400">{data.temperature} °C</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">BATTERY:</span>
                    <span>{data.batteryLevel}%</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">FUEL:</span>
                    <span>95%</span>
                  </div>
                  <div className="w-full bg-slate-800 rounded-full h-2.5 mt-2">
                      <div className="bg-green-400 h-2.5 rounded-full" style={{ width: '85%' }}></div>
                  </div>
                </div>
              );
            })}
        </div>

        {/* DIAGNOSTICS SECTION */}
        <div>
          <h2 className="text-xs font-bold tracking-widest text-slate-400 border-b border-slate-700 pb-2 mb-3">DIAGNOSTICS</h2>
          <ul className="flex flex-col gap-2 font-mono text-xs text-slate-300">
            <li>&gt; Solar Array: <span className={solarPanelDeployed ? "text-green-400" : "text-yellow-400"}>{solarPanelDeployed ? "DEPLOYED" : "RETRACTED"}</span></li>
            <li>&gt; Payload: <span className={payloadSecured ? "text-green-400" : "text-yellow-400"}>{payloadSecured ? "SECURED" : "DEPLOYED"}</span></li>
            <li>&gt; Power Gen: <span className="text-green-400">OPTIMAL</span></li>
          </ul>
        </div>

      </div>

      {/* COMMAND & CONTROL PANEL */}
      <div className="absolute bottom-4 left-4 right-4 h-16 z-10 bg-slate-900/80 backdrop-blur-md border border-slate-700 rounded-lg px-6 flex justify-between items-center shadow-lg">
        <div className="flex items-center gap-4">
          <h2 className="text-xs font-bold tracking-widest text-slate-400 pt-1 pr-2">COMMAND PANEL</h2>
          <button onClick={toggleSolarPanels} className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider">TOGGLE SOLAR PANELS</button>
          <button onClick={deployPayload} className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider">DEPLOY PAYLOAD</button>
          <button className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider">IMPLEMENT BURN</button>
          <button className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider ">DIVERT POWER</button>
        </div>
      </div>

    </div>
  );
}

export default App;
