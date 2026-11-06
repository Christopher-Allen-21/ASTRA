import React from "react";
import { afterEach, describe, expect, test, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import "@testing-library/jest-dom";
import App from "../App";
import { AuthProvider } from "../context/AuthContext";

vi.mock("../pages/MissionControl", () => ({
  default: () => <div>Simulation view</div>,
  isMissionControlRoute: () => false,
}));

describe("authentication routing", () => {
  afterEach(() => {
    localStorage.clear();
    window.history.replaceState(null, "", "/");
    vi.restoreAllMocks();
  });

  test("successful sign in opens mode selection even if the server returns an active session", async () => {
    localStorage.setItem("astra_session_id", "old-session");
    localStorage.setItem("astra_mode", "FREE_PLAY");
    global.fetch = vi.fn().mockResolvedValue({
      ok: true,
      json: async () => ({
        token: "auth-token",
        activeSessionId: "existing-session",
        mode: "SCENARIO",
      }),
    });

    render(
      <AuthProvider>
        <App />
      </AuthProvider>
    );

    fireEvent.change(screen.getByPlaceholderText("Username"), { target: { value: "pilot" } });
    fireEvent.change(screen.getByPlaceholderText("Password"), { target: { value: "secret123" } });
    fireEvent.click(screen.getByRole("button", { name: "Sign In" }));

    await waitFor(() => {
      expect(screen.getByRole("button", { name: "FREE PLAY" })).toBeInTheDocument();
      expect(screen.getByRole("button", { name: "SCENARIO #1" })).toBeInTheDocument();
    });

    expect(window.location.pathname).toBe("/mode-selection");
    expect(localStorage.getItem("astra_session_id")).toBeNull();
    expect(localStorage.getItem("astra_mode")).toBeNull();
  });
});
