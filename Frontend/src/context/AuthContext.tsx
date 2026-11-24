import React, { createContext, useContext, useEffect, useState } from "react";
import { API_URL } from "../config/api";

export type SimulationMode = "FREE_PLAY" | "SCENARIO";

interface AuthState {
  token: string | null;
  activeSessionId: string | null;
  mode: SimulationMode | null;
  // Guests play without an account; their sessions and mission results are not saved
  isGuest: boolean;
}

interface AuthContextType extends AuthState {
  setAuthData: (token: string, sessionId?: string | null, mode?: SimulationMode | null, isGuest?: boolean) => void;
  setActiveSession: (sessionId: string | null, mode: SimulationMode | null) => void;
  logout: () => void;
  authFetch: (url: string, options?: RequestInit) => Promise<Response>;
}

// A guest's debrief is handed over when the session ends, since the session is deleted on the server
export const GUEST_DEBRIEF_KEY = "astra_guest_debrief";

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [auth, setAuth] = useState<AuthState>(() => ({
    token: localStorage.getItem("astra_token"),
    activeSessionId: localStorage.getItem("astra_session_id"),
    mode: (localStorage.getItem("astra_mode") as SimulationMode) || null,
    isGuest: localStorage.getItem("astra_guest") === "true",
  }));

  const setAuthData = (token: string, sessionId: string | null = null, mode: SimulationMode | null = null, isGuest = false) => {
    localStorage.setItem("astra_token", token);
    if (isGuest) localStorage.setItem("astra_guest", "true");
    else localStorage.removeItem("astra_guest");
    if (sessionId) localStorage.setItem("astra_session_id", sessionId);
    else localStorage.removeItem("astra_session_id");

    if (mode) localStorage.setItem("astra_mode", mode);
    else localStorage.removeItem("astra_mode");

    setAuth({ token, activeSessionId: sessionId, mode, isGuest });
  };

  const setActiveSession = (sessionId: string | null, mode: SimulationMode | null) => {
    if (sessionId) localStorage.setItem("astra_session_id", sessionId);
    else localStorage.removeItem("astra_session_id");

    if (mode) localStorage.setItem("astra_mode", mode);
    else localStorage.removeItem("astra_mode");

    setAuth((prev) => ({ ...prev, activeSessionId: sessionId, mode }));
  };

  const logout = () => {
    // A guest who leaves is gone for good, so delete the guest account and everything it created
    const token = localStorage.getItem("astra_token");
    if (token && localStorage.getItem("astra_guest") === "true") {
      fetch(`${API_URL}/api/auth/guest`, {
        method: "DELETE",
        headers: { Authorization: `Bearer ${token}` },
        keepalive: true,
      }).catch(() => {
        // The server removes abandoned guest accounts on its own once their token expires
      });
    }

    localStorage.removeItem("astra_token");
    localStorage.removeItem("astra_session_id");
    localStorage.removeItem("astra_mode");
    localStorage.removeItem("astra_guest");
    sessionStorage.removeItem(GUEST_DEBRIEF_KEY);
    setAuth({ token: null, activeSessionId: null, mode: null, isGuest: false });
  };

  useEffect(() => {
    const validateSavedToken = async () => {
      const token = localStorage.getItem("astra_token");
      if (!token) return;

      try {
        const response = await fetch(`${API_URL}/api/auth/me`, {
          headers: { Authorization: `Bearer ${token}` },
        });
        if (response.status === 401) logout();
      } 
      catch {
        // Stay logged in if the server can't be reached; the token may still be valid
        // Backend still checks validity of token each API request (if token no longer valid user will still see screen but no data)
      }
    };

    validateSavedToken();
  }, []);

  const authFetch = async (url: string, options: RequestInit = {}) => {
    const headers = new Headers(options.headers);
    headers.set("Content-Type", "application/json");
    if (auth.token) {
      headers.set("Authorization", `Bearer ${auth.token}`);
    }
    return fetch(url, { ...options, headers });
  };

  return (
    <AuthContext.Provider value={{ ...auth, setAuthData, setActiveSession, logout, authFetch }}>
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) throw new Error("useAuth must be used within an AuthProvider");
  return context;
};