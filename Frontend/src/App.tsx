import React from "react";
import { useAuth } from "./context/AuthContext";
import { Authenticate } from "./pages/Authenticate";
import MissionControl, { isMissionControlRoute } from "./pages/MissionControl";
import ModeSelection from "./pages/ModeSelection";

const AppContent: React.FC = () => {
  const { token, activeSessionId, mode } = useAuth();
  const path = window.location.pathname;

  if (!token) {
    return <Authenticate />;
  }

  if (isMissionControlRoute(path)) {
    if (!activeSessionId || !mode) {
      return <ModeSelection />;
    }

    return <MissionControl />;
  }

  if (activeSessionId && mode) {
    return <MissionControl />;
  }

  if (path == "/signup") {
    return <Authenticate />
  }

  if (path == "/login") {
    return <Authenticate />
  }

  if (path === "/mode-selection") {
    return <ModeSelection />;
  }

  return <ModeSelection />;
};

export default function App() {
  return (
    <main className="flex min-h-screen items-start justify-center bg-slate-950 px-5 pb-12 pt-16 text-slate-100 sm:pt-24 md:pt-32 sm:px-8">
      <div className="w-full max-w-4xl text-center">
        <h1 className="m-0 text-4xl font-extrabold tracking-[0.12em] text-blue-300 drop-shadow-[0_0_24px_rgba(96,165,250,0.2)] sm:text-5xl md:text-6xl">ASTRA MISSION CONTROL</h1>
        <div className="mx-auto mt-12 grid w-full max-w-2xl grid-cols-1 gap-4 sm:grid-cols-2 sm:gap-6">
          <a href="/mission-control?scenario=freeplay" className="flex min-h-12 items-center justify-center rounded border border-slate-600 bg-slate-900 px-6 py-6 text-lg font-bold text-slate-100 hover:bg-slate-800 sm:text-xl">FREE PLAY</a>
          <a href="/mission-control?scenario=1" className="flex min-h-12 items-center justify-center rounded border border-slate-600 bg-slate-900 px-6 py-6 text-lg font-bold text-slate-100 hover:bg-slate-800 sm:text-xl">SCENARIO #1</a>
        </div>
      </div>
    </main>
  );
  return <AppContent />;
}
