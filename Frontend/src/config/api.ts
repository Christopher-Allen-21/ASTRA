const LOCAL_API_URL = "http://localhost:4002";
const LOCAL_WS_URL = "ws://localhost:4002/ws/telemetry";

export const API_URL = import.meta.env.VITE_API_URL || LOCAL_API_URL;
export const WS_URL = import.meta.env.VITE_WS_URL || LOCAL_WS_URL;
