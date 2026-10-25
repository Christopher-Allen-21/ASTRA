import ReactDOM from "react-dom/client";
import App from "./App";
import MissionControl, { isMissionControlRoute } from "./pages/MissionControl";

const container = document.getElementById("wrapper");

if (!container) {
  throw new Error('Root element "wrapper" not found');
}

const root = ReactDOM.createRoot(container);
const path = window.location.pathname;
root.render(isMissionControlRoute(path) ? <MissionControl /> : <App />);