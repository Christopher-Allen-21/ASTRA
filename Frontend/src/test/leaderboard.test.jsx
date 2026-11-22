import React from "react";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import "@testing-library/jest-dom";
import Leaderboard from "../pages/Leaderboard";

const scenarios = [
  { id: 2, name: "Second Scenario" },
  { id: 1, name: "First Scenario" }
];

const leaderboardRows = {
  1: [
    {
      username: "pilot-one",
      totalScore: 90.25,
      completedMissions: 3,
      failedMissions: 1,
      bestSuccessfulCompletionTime: 123.45
    }
  ],
  2: [
    {
      username: "pilot-two",
      totalScore: 75,
      completedMissions: 2,
      failedMissions: 0,
      bestSuccessfulCompletionTime: null
    }
  ]
};

const installLeaderboardFetch = () => {
  global.fetch = vi.fn((url) => {
    if (String(url).endsWith("/api/scenarios")) {
      return Promise.resolve({ ok: true, json: async () => scenarios });
    }
    const match = String(url).match(/\/api\/leaderboard\?scenarioId=(\d+)/);
    if (match) {
      return Promise.resolve({
        ok: true,
        json: async () => leaderboardRows[match[1]] ?? []
      });
    }
    return Promise.reject(new Error(`Unexpected request: ${url}`));
  });
};

const stubLocationAssign = () => {
  const assign = vi.fn();
  vi.stubGlobal("location", {
    assign,
    href: `http://localhost${window.location.pathname}${window.location.search}`,
    origin: "http://localhost",
    pathname: window.location.pathname,
    search: window.location.search
  });
  return assign;
};

describe("Global leaderboard", () => {
  beforeEach(() => {
    localStorage.clear();
    window.history.replaceState(null, "", "/leaderboard");
    installLeaderboardFetch();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
    window.history.replaceState(null, "", "/");
    vi.clearAllMocks();
  });

  test("Stats for the selected Scenario are displayed and sorted properly", async () => {
    window.history.replaceState(null, "", "/leaderboard?scenarioId=2");
    render(<Leaderboard />);

    expect(await screen.findByText("Second Scenario")).toBeInTheDocument();
    expect(screen.getByRole("tab", { name: "SCENARIO #1" })).toHaveAttribute("title", "First Scenario");
    expect(screen.getByRole("tab", { name: "SCENARIO #2" })).toHaveAttribute("aria-selected", "true");
    expect(await screen.findByText("pilot-two")).toBeInTheDocument();
    expect(screen.getByText("75.0")).toBeInTheDocument();
    expect(screen.getByText("-")).toBeInTheDocument();
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/leaderboard?scenarioId=2"),
      expect.anything()
    );
  });

  test("Cicking on a scenario tab loads its leaderboard", async () => {
    render(<Leaderboard />);

    expect(await screen.findByText("First Scenario")).toBeInTheDocument();
    expect(await screen.findByText("pilot-one")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("tab", { name: "SCENARIO #2" }));

    await waitFor(() => expect(window.location.search).toContain("scenarioId=2"));
    expect(await screen.findByText("Second Scenario")).toBeInTheDocument();
    expect(await screen.findByText("pilot-two")).toBeInTheDocument();
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/leaderboard?scenarioId=2"),
      expect.anything()
    );
  });

  test("Displays a message if no one has flown the selected scenario", async () => {
    global.fetch.mockImplementation(() => Promise.resolve({ ok: true, json: async () => [] }));
    render(<Leaderboard />);

    expect(await screen.findByText("No one has flown this scenario yet.")).toBeInTheDocument();
    expect(screen.queryByRole("tablist", { name: "Scenarios" })).not.toBeInTheDocument();
    expect(global.fetch).toHaveBeenCalledTimes(1);
  });

  test("Displays an error message when scenario loading fails", async () => {
    global.fetch.mockResolvedValue({
      ok: false,
      status: 500,
      text: async () => "Scenarios unavailable"
    });
    render(<Leaderboard />);

    expect(await screen.findByRole("alert")).toHaveTextContent("Scenarios unavailable");
    expect(global.fetch).toHaveBeenCalledTimes(1);
  });

  test("Displays an error message when leaderboard loading fails", async () => {
    global.fetch.mockImplementation((url) => {
      if (String(url).endsWith("/api/scenarios")) {
        return Promise.resolve({ ok: true, json: async () => scenarios });
      }
      return Promise.resolve({
        ok: false,
        status: 503,
        text: async () => "Leaderboard unavailable"
      });
    });
    render(<Leaderboard />);

    expect(await screen.findByRole("alert")).toHaveTextContent("Leaderboard unavailable");
  });

  test.each([
    ["?fromDebrief=session%20one", "BACK TO DEBRIEF", "/debrief?sessionId=session%20one"],
    ["", "RETURN TO MODE SELECTION", "/mode-selection"]
  ])("Clicking the back button from %s returns to the correct page", async (query, buttonName, destination) => {
    window.history.replaceState(null, "", `/leaderboard${query}`);
    const assign = stubLocationAssign();
    render(<Leaderboard />);

    await screen.findByRole("heading", { name: "Global Leaderboard" });
    fireEvent.click(screen.getByRole("button", { name: buttonName }));

    expect(assign).toHaveBeenCalledWith(destination);
  });
});
