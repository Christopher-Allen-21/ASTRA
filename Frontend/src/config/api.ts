const LOCAL_API_URL = "http://localhost:4002";
const LOCAL_WS_URL = "ws://localhost:4002/ws/telemetry";

export const API_URL = import.meta.env.VITE_API_URL || LOCAL_API_URL;
export const WS_URL = import.meta.env.VITE_WS_URL || LOCAL_WS_URL;

export function getAuthToken(): string | null {
  return localStorage.getItem("astra_token");
}

export function authFetch(url: string, options: RequestInit = {}) {
  const headers = new Headers(options.headers);
  headers.set("Content-Type", "application/json");

  const token = getAuthToken();
  if (token) {
    headers.set("Authorization", `Bearer ${token}`);
  }

  return fetch(url, { ...options, headers });
}