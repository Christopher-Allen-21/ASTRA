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
    window.history.replaceState(null, "", "/login");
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

    expect(window.location.pathname).toBe("/");
    expect(localStorage.getItem("astra_session_id")).toBeNull();
    expect(localStorage.getItem("astra_mode")).toBeNull();
  });

  test("a rejected saved token opens the login page", async () => {
    localStorage.setItem("astra_token", "expired-token");
    localStorage.setItem("astra_session_id", "old-session");
    localStorage.setItem("astra_mode", "FREE_PLAY");
    global.fetch = vi.fn().mockResolvedValue({ status: 401 });

    render(
      <AuthProvider>
        <App />
      </AuthProvider>
    );

    expect(await screen.findByPlaceholderText("Username")).toBeInTheDocument();
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/auth/me"),
      expect.objectContaining({ headers: { Authorization: "Bearer expired-token" } })
    );
    expect(localStorage.getItem("astra_token")).toBeNull();
    expect(localStorage.getItem("astra_session_id")).toBeNull();
  });

  test("a saved token stays logged in when the server can't be reached", async () => {
    localStorage.setItem("astra_token", "auth-token");
    global.fetch = vi.fn().mockRejectedValue(new Error("Network down"));

    render(
      <AuthProvider>
        <App />
      </AuthProvider>
    );

    expect(await screen.findByRole("button", { name: "FREE PLAY" })).toBeInTheDocument();
    await waitFor(() => expect(global.fetch).toHaveBeenCalled());
    expect(localStorage.getItem("astra_token")).toBe("auth-token");
  });

  test("the root stays in the simulation while one is running", async () => {
    localStorage.setItem("astra_token", "auth-token");
    localStorage.setItem("astra_session_id", "running-session");
    localStorage.setItem("astra_mode", "FREE_PLAY");
    global.fetch = vi.fn().mockResolvedValue({ status: 200 });

    render(
      <AuthProvider>
        <App />
      </AuthProvider>
    );

    expect(await screen.findByText("Simulation view")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "FREE PLAY" })).not.toBeInTheDocument();
    expect(window.location.pathname).toBe("/");
  });

  test("/login opens mode selection at the root when already logged in", async () => {
    localStorage.setItem("astra_token", "auth-token");
    window.history.replaceState(null, "", "/login");
    global.fetch = vi.fn().mockResolvedValue({ status: 200 });

    render(
      <AuthProvider>
        <App />
      </AuthProvider>
    );

    expect(await screen.findByRole("button", { name: "FREE PLAY" })).toBeInTheDocument();
    expect(window.location.pathname).toBe("/");
  });

  test("Log Out on mode selection clears the token and opens the login page", async () => {
    localStorage.setItem("astra_token", "auth-token");

    render(
      <AuthProvider>
        <App />
      </AuthProvider>
    );

    fireEvent.click(screen.getByRole("button", { name: "LOG OUT" }));

    expect(await screen.findByPlaceholderText("Username")).toBeInTheDocument();
    expect(window.location.pathname).toBe("/login");
    expect(localStorage.getItem("astra_token")).toBeNull();
  });
});
