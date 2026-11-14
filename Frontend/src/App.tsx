import React from "react";
import { useAuth } from "./context/AuthContext";
import { Authenticate } from "./pages/Authenticate";
import MissionControl, { isMissionControlRoute } from "./pages/MissionControl";
import ModeSelection from "./pages/ModeSelection";
import MissionDebrief from "./pages/MissionDebrief";
import Leaderboard from "./pages/Leaderboard";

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

  if (path === "/debrief") {
    return <MissionDebrief />;
  }
  
  if (path === "/leaderboard") {
    return <Leaderboard />;
  }
  
  return <ModeSelection />;
};

export default function App() {
  return <AppContent />;
}
