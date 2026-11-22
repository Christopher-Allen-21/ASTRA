import React from "react";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { fireEvent, render, screen } from "@testing-library/react";
import "@testing-library/jest-dom";
import MissionDebrief from "../pages/MissionDebrief";
import { AuthProvider } from "../context/AuthContext";

const locationAssign = vi.fn();

const renderDebrief = () => render(
  <AuthProvider>
    <MissionDebrief />
  </AuthProvider>
);

const completedDebrief = {
  sessionId: "url-session",
  missionRunId: 7,
  status: "COMPLETED",
  elapsedSeconds: 123.45,
  completedObjectives: 3,
  failedObjectives: 0,
  score: 87.65,
  scenarioId: 4
};

describe("Mission debrief", () => {
  beforeEach(() => {
    localStorage.clear();
    window.history.replaceState(null, "", "/debrief");
    vi.stubGlobal("location", {
      assign: locationAssign,
      origin: "http://localhost",
      pathname: "/debrief",
      search: ""
    });
    global.fetch = vi.fn().mockResolvedValue({
      ok: true,
      json: async () => completedDebrief
    });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
    window.history.replaceState(null, "", "/");
    vi.clearAllMocks();
  });

  test("Loads and displays the debrief associated with the session ID", async () => {
    localStorage.setItem("astra_session_id", "stored-session");
    window.history.replaceState(null, "", "/debrief?sessionId=url-session");
    vi.stubGlobal("location", {
      assign: locationAssign,
      origin: "http://localhost",
      pathname: "/debrief",
      search: "?sessionId=url-session"
    });

    renderDebrief();

    expect(await screen.findByText("Mission Completed")).toBeInTheDocument();
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/debrief/url-session"),
      expect.anything()
    );
    expect(screen.getByText("123.5 s")).toBeInTheDocument();
    expect(screen.getByText("3")).toBeInTheDocument();
    expect(screen.getByText("0")).toBeInTheDocument();
    expect(screen.getByText("87.7")).toBeInTheDocument();
  });

  test("If there is no session ID in the URL, use the stored session ID and presents a failed mission", async () => {
    localStorage.setItem("astra_session_id", "stored-session");
    global.fetch.mockResolvedValue({
      ok: true,
      json: async () => ({ ...completedDebrief, status: "FAILED", scenarioId: null })
    });

    renderDebrief();

    expect(await screen.findByText("Mission Failed")).toBeInTheDocument();
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/debrief/stored-session"),
      expect.anything()
    );
  });

  test("If no session ID is available, show an error and do not request a debrief", async () => {
    renderDebrief();
    
    expect(await screen.findByRole("alert")).toHaveTextContent("Missing session identifier.");
    expect(global.fetch).not.toHaveBeenCalled();
  });

  test("If loading the debrief fails, show an error", async () => {
    global.fetch.mockResolvedValue({
      ok: false,
      status: 500,
      text: async () => "Debrief unavailable"
    });
    window.history.replaceState(null, "", "/debrief?sessionId=session-1");
    vi.stubGlobal("location", {
      assign: locationAssign,
      origin: "http://localhost",
      pathname: "/debrief",
      search: "?sessionId=session-1"
    });

    renderDebrief();

    expect(await screen.findByRole("alert")).toHaveTextContent("Debrief unavailable");
  });

  test("If the debrief request is rejected, show an error", async () => {
    global.fetch.mockRejectedValue(new Error("Network down"));
    window.history.replaceState(null, "", "/debrief?sessionId=session-1");
    vi.stubGlobal("location", {
      assign: locationAssign,
      origin: "http://localhost",
      pathname: "/debrief",
      search: "?sessionId=session-1"
    });

    renderDebrief();

    expect(await screen.findByRole("alert")).toHaveTextContent("Network down");
  });

  test("Clicking the return to mode selection button clears the active session", () => {
    localStorage.setItem("astra_session_id", "session-1");
    localStorage.setItem("astra_mode", "SCENARIO");
    renderDebrief();

    fireEvent.click(screen.getByRole("button", { name: "RETURN TO MODE SELECTION" }));

    expect(localStorage.getItem("astra_session_id")).toBeNull();
    expect(localStorage.getItem("astra_mode")).toBeNull();
    expect(locationAssign).toHaveBeenCalledWith("/mode-selection");
  });

  test("Clicking the global leaderboard button navigates to the leaderboard", async () => {
    window.history.replaceState(null, "", "/debrief?sessionId=session-1");
    vi.stubGlobal("location", {
      assign: locationAssign,
      origin: "http://localhost",
      pathname: "/debrief",
      search: "?sessionId=session-1"
    });
    renderDebrief();

    await screen.findByText("Mission Completed");
    fireEvent.click(screen.getByRole("button", { name: "GLOBAL LEADERBOARD" }));

    expect(locationAssign).toHaveBeenCalledWith("/leaderboard?fromDebrief=session-1&scenarioId=4");
  });
});
