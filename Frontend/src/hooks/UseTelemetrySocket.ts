import { useEffect, useRef, useState, useCallback } from "react";
import { WS_URL, getAuthToken } from "../config/api";

export interface OrbitPathPoint {
  x: number;
  y: number;
  z: number;
}

export interface OrbitalTelemetry {
  id: number;
  name: string;
  latitude: number;
  longitude: number;
  altitude: number;
  velocity: number;
  temperature: number;
  batteryLevel: number;
  fuelLevel: number;
  activePowerSource: "BATTERY" | "FUEL";
  orbitPath: OrbitPathPoint[];
}

interface TelemetryFrame {
  type: string;
  timestamp: string;
  satellites: OrbitalTelemetry[];
  speedMultiplier: number;
}

const TAB_HIDDEN_PAUSE_MS = 60_000; // Pause CPU after 60s in a background tab
const USER_INACTIVITY_PAUSE_MS = 5 * 60_000; // Pause CPU after 5m of no mouse/keyboard input

export function useTelemetrySocket(sessionId: string | null) {
  const [satellites, setSatellites] = useState<OrbitalTelemetry[]>([]);
  const [speedMultiplier, setSpeedMultiplier] = useState<number>(1);
  const [isIdlePaused, setIsIdlePaused] = useState<boolean>(false);

  const wsRef = useRef<WebSocket | null>(null);
  const hiddenTimerRef = useRef<number | null>(null);
  const idleTimerRef = useRef<number | null>(null);

  const sendPresenceMessage = useCallback((type: "USER_IDLE" | "USER_ACTIVE") => {
    if (wsRef.current?.readyState === WebSocket.OPEN) {
      wsRef.current.send(JSON.stringify({ type }));
    }
    setIsIdlePaused(type === "USER_IDLE");
  }, []);

  const resumeFromIdle = useCallback(() => {
    sendPresenceMessage("USER_ACTIVE");
  }, [sendPresenceMessage]);

  useEffect(() => {
    if (!sessionId) return;

    const url = new URL(WS_URL);
    url.searchParams.set("sessionId", sessionId);
    const token = getAuthToken();
    if (token) url.searchParams.set("token", token);
    const ws = new WebSocket(url.toString());
    wsRef.current = ws;

    ws.onmessage = (event) => {
      try {
        const frame: TelemetryFrame = JSON.parse(event.data);
        if (frame.type === "orbital.telemetry") {
          setSatellites(frame.satellites);
          setSpeedMultiplier(frame.speedMultiplier);
        }
      } catch (err) {
        console.error("Failed to parse telemetry frame", err);
      }
    };

    // Pause CPU when the browser tab is hidden for > 60 seconds
    const handleVisibilityChange = () => {
      if (document.hidden) {
        hiddenTimerRef.current = window.setTimeout(() => {
          sendPresenceMessage("USER_IDLE");
        }, TAB_HIDDEN_PAUSE_MS);
      } else {
        if (hiddenTimerRef.current) clearTimeout(hiddenTimerRef.current);
        sendPresenceMessage("USER_ACTIVE");
      }
    };

    // Pause CPU when the user has not moved the mouse or pressed a key for 5 minutes
    const resetInactivityTimer = () => {
      if (idleTimerRef.current) clearTimeout(idleTimerRef.current);
      idleTimerRef.current = window.setTimeout(() => {
        sendPresenceMessage("USER_IDLE");
      }, USER_INACTIVITY_PAUSE_MS);
    };

    document.addEventListener("visibilitychange", handleVisibilityChange);
    window.addEventListener("mousemove", resetInactivityTimer);
    window.addEventListener("keydown", resetInactivityTimer);
    resetInactivityTimer();

    return () => {
      if (hiddenTimerRef.current) clearTimeout(hiddenTimerRef.current);
      if (idleTimerRef.current) clearTimeout(idleTimerRef.current);
      document.removeEventListener("visibilitychange", handleVisibilityChange);
      window.removeEventListener("mousemove", resetInactivityTimer);
      window.removeEventListener("keydown", resetInactivityTimer);
      ws.close();
    };
  }, [sessionId, sendPresenceMessage]);

  return { satellites, speedMultiplier, isIdlePaused, resumeFromIdle };
}