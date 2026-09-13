import {useState} from "react";
import { renderToStaticMarkup } from "react-dom/server";

import { Viewer, Entity, BillboardGraphics } from "resium";
import { Cartesian3, Color } from "cesium";
import "cesium/Build/Cesium/Widgets/widgets.css";


import { MdLocationPin } from "react-icons/md";
import { MdSatelliteAlt } from "react-icons/md";

import PauseButton from "./components/pause-button";

function App() {
  const [isPaused, setIsPaused] = useState(false);

  const satellitePos = Cartesian3.fromDegrees(-75.59777, 40.03883, 550000);
  const satellitePin = `data:image/svg+xml,${encodeURIComponent(renderToStaticMarkup(<MdSatelliteAlt color="white" />))}`;

  const JSCPos = Cartesian3.fromDegrees(-95.088889, 29.558333, 0);
  const JSCPin = `data:image/svg+xml,${encodeURIComponent(renderToStaticMarkup(<MdLocationPin color="#00c950" />))}`;

  return (
    <div className="relative w-screen h-screen overflow-hidden bg-black text-slate-200 font-sans">
      
      {/* 1. 3D Visualization Background */}
      <div className="absolute inset-0 z-0">
        <Viewer 
          full 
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
          <Entity
            position={satellitePos}
            name="Satellite"
            description="A satellite in low Earth orbit"
          >
            <BillboardGraphics
              image={satellitePin}
              color={Color.fromCssColorString("#FFFFFF")}
              width={24}
              height={24}
            />
          </Entity>

          <Entity
            position={JSCPos}
            name="Johnson Space Center"
            description="NASA's Johnson Space Center in Houston, Texas"
          >
              <BillboardGraphics
                image={JSCPin}
                width={20}
                height={20}
              />
          </Entity>
        </Viewer>
      </div>

      {/* 2. Top Bar: Gamification & Scenarios */}
      <div className="absolute top-0 inset-x-0 h-14 z-10 bg-slate-900/80 backdrop-blur-md border-b border-slate-700 flex justify-between items-center px-6 shadow-lg">
        <div className="flex items-center gap-4 text-sm font-bold tracking-widest">
          <span className="text-blue-400">ASTRA MISSION CONTROL</span>
        </div>
        <div className="flex items-center gap-6">
          <span className="font-bold text-slate-300 px-3 py-1 bg-slate-800 rounded-full border border-slate-600 cursor-pointer hover:bg-slate-700">SCENARIO: LEO-01</span>
          <PauseButton isPaused={isPaused} onToggle={(next) => setIsPaused(next)} className="px-3 py-1 rounded-full border bg-slate-800 border-slate-600 hover:bg-slate-700" />
        </div>
      </div>

      {/* 3. Left Panel: Telemetry Dashboard */}
      <div className="absolute top-20 left-4 bottom-24 w-80 z-10 bg-slate-900/80 backdrop-blur-md border border-slate-700 rounded-lg p-5 shadow-lg flex flex-col gap-6">
        
        {/* COMMUNICATION STATUS SECTION */}
        <div>
          <h2 className="text-xs font-bold tracking-widest text-slate-400 border-b border-slate-700 pb-2 mb-3">COMMUNICATION STATUS</h2>
          <div className="flex flex-col gap-3">
            {/* Status Badge */}
            <div className="flex items-center justify-center gap-2 border border-green-500/50 bg-green-500/10 px-4 py-2 rounded-full w-full">
              <div className="w-2 h-2 rounded-full bg-green-500 animate-pulse"></div>
              <span className="text-green-400 font-mono text-sm font-bold">IN CONTACT</span>
            </div>
            {/* Countdown */}
            <div className="flex justify-between items-center text-sm mt-1">
              <span className="text-slate-400">Time until next contact:</span>
              <span className="font-mono">5 min</span>
            </div>
          </div>
        </div>

        {/* LIVE TELEMETRY SECTION */}
        <div>
          <h2 className="text-xs font-bold tracking-widest text-slate-400 border-b border-slate-700 pb-2 mb-3">LIVE TELEMETRY</h2>
          <div className="flex flex-col gap-2 font-mono text-sm">
            <div className="flex justify-between">
              <span className="text-slate-400">TEMPERATURE:</span>
              <span className="text-green-400">-12.5 °C</span>
            </div>
            <div className="flex justify-between">
              <span className="text-slate-400">SPEED:</span>
              <span>7.66 km/s</span>
            </div>
            <div className="flex justify-between">
              <span className="text-slate-400">ALTITUDE:</span>
              <span>528.4 km</span>
            </div>
            <div className="flex justify-between">
              <span className="text-slate-400">BATTERY:</span>
              <span>95%</span>
            </div>
            <div className="flex justify-between">
              <span className="text-slate-400">FUEL:</span>
              <span>95%</span>
            </div>
            <div className="w-full bg-neutral-quaternary rounded-full h-2.5 mt-2">
                <div className="bg-danger h-2.5 rounded-full" style={{ width: '85%' }}></div>
            </div>
          </div>
        </div>

        {/* DIAGNOSTICS SECTION */}
        <div>
          <h2 className="text-xs font-bold tracking-widest text-slate-400 border-b border-slate-700 pb-2 mb-3">DIAGNOSTICS</h2>
          <ul className="flex flex-col gap-2 font-mono text-xs text-slate-300">
            <li>&gt; Solar Array: <span className="text-green-400">DEPLOYED</span></li>
            <li>&gt; Payload: <span className="text-green-400">SECURED</span></li>
            <li>&gt; Power Gen: <span className="text-green-400">OPTIMAL</span></li>
          </ul>
        </div>

      </div>

      {/* 4. Bottom Bar: Command & Control */}
      <div className="absolute bottom-4 left-4 right-4 h-16 z-10 bg-slate-900/80 backdrop-blur-md border border-slate-700 rounded-lg px-6 flex justify-between items-center shadow-lg">
        <div className="flex items-center gap-4">
          <h2 className="text-xs font-bold tracking-widest text-slate-400 pt-1 pr-2">COMMAND PANEL</h2>
          <button className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider">DEPLOY SOLAR PANEL</button>
          <button className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider">DEPLOY PAYLOAD</button>
          <button className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider">IMPLEMENT BURN</button>
          <button className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider ">DIVERT POWER</button>
        </div>
      </div>

    </div>
  );
}

export default App;