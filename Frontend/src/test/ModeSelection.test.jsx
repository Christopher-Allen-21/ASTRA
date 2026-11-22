import React from "react";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import "@testing-library/jest-dom";
import ModeSelection from "../pages/ModeSelection";
import { AuthProvider } from "../context/AuthContext";

const locationAssign = vi.fn();

const renderModeSelection = () => render(
  <AuthProvider>
    <ModeSelection />
  </AuthProvider>
);

describe("Mode selection", () => {
  beforeEach(() => {
    localStorage.clear();
    localStorage.setItem("astra_token", "auth-token");
    window.history.replaceState(null, "", "/mode-selection");
    vi.stubGlobal("location", {
      assign: locationAssign,
      origin: "http://localhost",
      pathname: "/mode-selection",
      search: ""
    });
    global.fetch = vi.fn((url, options = {}) => {
      if (String(url).endsWith("/api/auth/me")) {
        return Promise.resolve({ status: 200 });
      }
      const mode = JSON.parse(options.body).mode;
      return Promise.resolve({
        ok: true,
        json: async () => ({ id: "session-1", mode })
      });
    });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
    window.history.replaceState(null, "", "/");
    vi.clearAllMocks();
  });

  test.each([
    ["FREE PLAY", "FREE_PLAY", "/mission-control?scenario=freeplay"],
    ["SCENARIOS", "SCENARIO", "/mission-control?scenario=1"]
  ])("Clicking %s creates the matching session and navigates to its destination", async (label, mode, destination) => {
    renderModeSelection();

    fireEvent.click(screen.getByRole("button", { name: label }));

    await waitFor(() => expect(locationAssign).toHaveBeenCalledWith(destination));
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/simulation/sessions"),
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ mode })
      })
    );
    expect(localStorage.getItem("astra_session_id")).toBe("session-1");
    expect(localStorage.getItem("astra_mode")).toBe(mode);
  });

  test("Clicking the start button disables mode and logout controls while a session is starting", async () => {
    let resolveStart;
    global.fetch.mockImplementation((url) => {
      if (String(url).endsWith("/api/auth/me")) {
        return Promise.resolve({ status: 200 });
      }
      return new Promise(resolve => {
        resolveStart = resolve;
      });
    });
    renderModeSelection();

    fireEvent.click(screen.getByRole("button", { name: "FREE PLAY" }));

    await waitFor(() => expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/simulation/sessions"),
      expect.anything()
    ));
    expect(screen.getByRole("button", { name: "STARTING..." })).toBeDisabled();
    expect(screen.getByRole("button", { name: "SCENARIOS" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "LOG OUT" })).toBeDisabled();

    resolveStart({
      ok: true,
      json: async () => ({ id: "session-1", mode: "FREE_PLAY" })
    });
    await waitFor(() => expect(locationAssign).toHaveBeenCalled());
  });

  test("Clicking the start button shows the server message and re-enables controls when session creation fails", async () => {
    global.fetch.mockImplementation((url) => {
      if (String(url).endsWith("/api/auth/me")) {
        return Promise.resolve({ status: 200 });
      }
      return Promise.resolve({
        ok: false,
        json: async () => ({ message: "A session is already running." })
      });
    });
    renderModeSelection();

    fireEvent.click(screen.getByRole("button", { name: "SCENARIOS" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("A session is already running.");
    expect(screen.getByRole("button", { name: "FREE PLAY" })).toBeEnabled();
    expect(screen.getByRole("button", { name: "SCENARIOS" })).toBeEnabled();
    expect(locationAssign).not.toHaveBeenCalled();
  });

  test("When a session creation request fails, an error message is displayed", async () => {
    global.fetch.mockImplementation((url) => {
      if (String(url).endsWith("/api/auth/me")) {
        return Promise.resolve({ status: 200 });
      }
      return Promise.reject(new Error("Network down"));
    });
    renderModeSelection();

    fireEvent.click(screen.getByRole("button", { name: "FREE PLAY" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("Network down");
    expect(screen.getByRole("button", { name: "FREE PLAY" })).toBeEnabled();
    expect(locationAssign).not.toHaveBeenCalled();
  });

  test("Clicking the logout button clears authentication and session data", async () => {
    localStorage.setItem("astra_session_id", "session-1");
    localStorage.setItem("astra_mode", "FREE_PLAY");
    vi.unstubAllGlobals();
    renderModeSelection();

    fireEvent.click(screen.getByRole("button", { name: "LOG OUT" }));

    expect(localStorage.getItem("astra_token")).toBeNull();
    expect(localStorage.getItem("astra_session_id")).toBeNull();
    expect(localStorage.getItem("astra_mode")).toBeNull();
    expect(window.location.pathname).toBe("/login");
  });

  test("Clicking the global leaderboard button navigates to the leaderboard screen", async () => {
    renderModeSelection();

    expect(screen.getByRole("link", { name: "LEADERBOARD" })).toHaveAttribute("href", "/leaderboard");
  });
});
