import React from "react";
import { afterEach, describe, expect, test, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import "@testing-library/jest-dom";
import App from "../App";
import MissionDebrief from "../pages/MissionDebrief";
import ModeSelection from "../pages/ModeSelection";
import { AuthProvider, GUEST_DEBRIEF_KEY } from "../context/AuthContext";

vi.mock("../pages/MissionControl", () => ({
  default: () => <div>Simulation view</div>,
  isMissionControlRoute: () => false,
}));

const withAuth = (ui) => render(<AuthProvider>{ui}</AuthProvider>);

describe("guest mode", () => {
  afterEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    window.history.replaceState(null, "", "/");
    vi.restoreAllMocks();
  });

  test("Playing as a guest warns that progress isn't saved and opens mode selection", async () => {
    window.history.replaceState(null, "", "/login");
    global.fetch = vi.fn().mockResolvedValue({
      ok: true,
      json: async () => ({ token: "guest-token", username: "guest-1234abcd", guest: true }),
    });

    withAuth(<App />);

    expect(screen.getByText(/Guest progress will not be saved/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "PLAY AS GUEST" }));

    await waitFor(() => {
      expect(screen.getByRole("button", { name: "FREE PLAY" })).toBeInTheDocument();
    });
    expect(global.fetch).toHaveBeenCalledWith(expect.stringMatching(/\/api\/auth\/guest$/), { method: "POST" });
    expect(localStorage.getItem("astra_token")).toBe("guest-token");
    expect(localStorage.getItem("astra_guest")).toBe("true");
    expect(screen.getByText(/You're playing as a guest/)).toBeInTheDocument();
  });

  test("Mode selection shows no guest notice for signed-in users", () => {
    localStorage.setItem("astra_token", "auth-token");
    global.fetch = vi.fn().mockResolvedValue({ status: 200 });

    withAuth(<ModeSelection />);

    expect(screen.queryByText(/You're playing as a guest/)).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "LOG OUT" })).toBeInTheDocument();
  });

  test("Leaving guest mode deletes the guest account on the server", async () => {
    localStorage.setItem("astra_token", "guest-token");
    localStorage.setItem("astra_guest", "true");
    global.fetch = vi.fn().mockResolvedValue({ status: 204, ok: true });

    withAuth(<ModeSelection />);
    fireEvent.click(screen.getByRole("button", { name: "SIGN IN" }));

    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringMatching(/\/api\/auth\/guest$/),
      expect.objectContaining({ method: "DELETE", headers: { Authorization: "Bearer guest-token" } })
    );
    expect(localStorage.getItem("astra_token")).toBeNull();
    expect(localStorage.getItem("astra_guest")).toBeNull();
  });

  test("A guest's debrief is shown from the result handed over when the session ended", async () => {
    localStorage.setItem("astra_token", "guest-token");
    localStorage.setItem("astra_guest", "true");
    sessionStorage.setItem(GUEST_DEBRIEF_KEY, JSON.stringify({
      sessionId: "gone",
      missionRunId: 1,
      status: "COMPLETED",
      elapsedSeconds: 42,
      completedObjectives: 2,
      failedObjectives: 0,
      score: 650,
      scenarioId: 1,
    }));
    global.fetch = vi.fn().mockResolvedValue({ status: 200 });

    withAuth(<MissionDebrief />);

    expect(await screen.findByText("Mission Completed")).toBeInTheDocument();
    expect(screen.getByText("650.0")).toBeInTheDocument();
    expect(screen.getByText(/doesn't count toward the leaderboard/)).toBeInTheDocument();
    expect(global.fetch).not.toHaveBeenCalledWith(expect.stringContaining("/api/debrief/"), expect.anything());
  });
});
