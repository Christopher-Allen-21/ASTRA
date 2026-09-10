import ReactDOM from "react-dom/client";
import App from "./App";

const container = document.getElementById("wrapper");

if (!container) {
  throw new Error('Root element "wrapper" not found');
}

const root = ReactDOM.createRoot(container);
root.render(<App />);