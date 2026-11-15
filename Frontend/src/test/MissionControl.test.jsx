import React from "react";
import { describe, test, expect, vi, beforeEach, afterEach } from "vitest";
import { cleanup, render, screen, fireEvent, waitFor } from "@testing-library/react";
import "@testing-library/jest-dom";
import MissionControl from "../pages/MissionControl";
import { AuthProvider } from "../context/AuthContext";

const renderMissionControl = () => render(
  <AuthProvider>
    <MissionControl />
  </AuthProvider>
);

// Mock CSS, resium, cesium, pause button, and some satellite and ground station data
// Testing doesn't support webGL which is why cesium and resium have to be mocked
// We are mocking satellite and ground station data so we don't have to use the prod database

vi.mock("cesium/Build/Cesium/Widgets/widgets.css", () => ({}));

vi.mock("resium", () => ({
  // Updated Viewer mock to forward refs so React doesn't throw a warning
  Viewer: React.forwardRef(({ children }, ref) => (
    <div ref={ref} data-testid="mock-viewer">{children}</div>
  )),
  Entity: ({ children, name }) => <div data-testid="mock-entity" data-name={name}>{children}</div>,
  BillboardGraphics: () => <div data-testid="mock-billboard" />,
  EllipseGraphics: () => <div data-testid="mock-ellipse" />,
  ModelGraphics: () => <div data-testid="mock-model" />,
}));

vi.mock("cesium", () => ({
  buildModuleUrl: vi.fn(),
  Cartesian3: { fromDegrees: vi.fn() },
  Color: {
    CYAN: { withAlpha: vi.fn(alpha => ({ alpha })) },
    ORANGE: { withAlpha: vi.fn(alpha => ({ alpha })) },
    YELLOW: { withAlpha: vi.fn(alpha => ({ alpha })) },
    GRAY: { withAlpha: vi.fn(alpha => ({ alpha })) },
    BLACK: { withAlpha: vi.fn(alpha => ({ alpha })) },
    TRANSPARENT: { withAlpha: vi.fn(alpha => ({ alpha })) }
  },
  EasingFunction: { QUADRATIC_IN: "QUADRATIC_IN" },
  HeadingPitchRange: vi.fn(),
  ImageryLayer: { fromProviderAsync: vi.fn() },
  TileMapServiceImageryProvider: { fromUrl: vi.fn() },
  SceneTransforms: { worldToWindowCoordinates: vi.fn() },
  Math: { toRadians: vi.fn() },
}));

vi.mock("../components/PauseButton", () => ({
  default: ({ isPaused, onToggle }) => (
    <button data-testid="mock-pause-button" onClick={() => onToggle(!isPaused)}>
      {isPaused ? "Play" : "Pause"}
    </button>
  )
}));

const mockSatellites = [
    {
        "altitude": 560127.1773544678,
        "argumentOfPerigee": 90.0,
        "batteryLevel": 100.0,
        "fuelLevel": 100.0,
        "activePowerSource": "BATTERY",
        "eccentricity": 1.0E-4,
        "id": 6,
        "inclination": 53.2,
        "latitude": 45.24366028127503,
        "longitude": 177.6383801103966,
        "mass": 295.0,
        "meanAnomaly": 180.0,
        "name": "STARLINK-1001",
        "orbitAltitudeType": "LEO",
        "orbitPathType": "INCLINED",
        "payloadDeployed": false,
        "raan": 45.0,
        "semiMajorAxis": 6928137.0,
        "solarPanelsDeployed": false,
        "temperature": 15.5,
        "velocity": 7585.760923279592
    }
];

const mockGroundStations = [
    {
        "altitude": 5.0,
        "id": 1,
        "latitude": 29.551811,
        "longitude": -95.098228,
        "name": "Johnson Space Center"
    },
    {
        "altitude": 0.0,
        "id": 2,
        "latitude": 28.5729,
        "longitude": -80.6490,
        "name": "Kennedy Space Center"
    }
];

const mockScenarios = [
    {
        "id": 1,
        "name": "Kennedy Launch: Atlantic Payload Drop",
        "description": "Launch from Kennedy Space Center into a LEO EQUATORIAL orbit and deploy the payload over the Atlantic Ocean within the specified range.",
        "launchSite": mockGroundStations[1],
        "objectives": [
            {
                "id": 1,
                "type": "DEPLOY_PAYLOAD",
                "description": "Deploy the payload within 300 km of the Atlantic drop zone (26.6°N, 59.8°W) between 450 and 600 km altitude",
                "parameters": { "latitude": 26.6, "longitude": -59.8, "radiusKm": 300.0, "minAltitude": 450000.0, "maxAltitude": 600000.0 }
            }
        ],
        "events": []
    }
];

const mockMission = {
    "status": "IN_PROGRESS",
    "elapsedSeconds": 0,
    "completedObjectiveIds": [],
    "failedObjectiveIds": [],
    "triggeredEventIds": []
};

// Create a Mock WebSocket class to simulate the live telemetry feed
class MockWebSocket {
  constructor(url) {
    this.url = url;
    // Simulate connection and message delivery slightly after instantiation
    setTimeout(() => {
      if (this.onopen) this.onopen();
      if (this.onmessage) {
        this.onmessage({
          data: JSON.stringify({
            type: "orbital.telemetry",
            satellites: mockSatellites
          })
        });
      }
    }, 10);
  }
  close() {
    if (this.onclose) this.onclose();
  }
}

describe("App Component - Astra Mission Control", () => {
  
  let originalWebSocket;
  let mockPanelsDeployed;

  beforeEach(() => {
    mockPanelsDeployed = false;
    // Override the global WebSocket with our mock
    originalWebSocket = global.WebSocket;
    global.WebSocket = MockWebSocket;

    // Reset global fetch mock before each test
    global.fetch = vi.fn((url, options) => {
      if (url.includes("/api/simulation/speed")) {
        const speedMultiplier = options?.body ? JSON.parse(options.body).speedMultiplier : 1;
        return Promise.resolve({ ok: true, json: () => Promise.resolve({ speedMultiplier }) });
      }
      if (url.includes("/api/simulation/pause")) {
        const paused = options?.method === "POST"
          ? JSON.parse(options.body).paused
          : false;
        return Promise.resolve({ ok: true, json: () => Promise.resolve({ paused }) });
      }
      if (url.includes("/api/scenarios")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve(mockScenarios) });
      }
      if (url.includes("/api/satellites/7/mission")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve(mockMission) });
      }
      if (url.endsWith("/api/satellites") && options?.method === "POST") {
        return Promise.resolve({ ok: true, json: () => Promise.resolve({ id: 7, solarPanelsDeployed: false }) });
      }
      if (url.includes("/api/ground-stations")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve(mockGroundStations) });
      }
      if (url.includes("/api/contacts/status")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve(null) });
      }
      if (url.includes("/commands/toggle-solar-panels?groundStationId=1")) {
        mockPanelsDeployed = !mockPanelsDeployed;
        return Promise.resolve({
          ok: true,
          json: () => Promise.resolve({ id: 6, solarPanelsDeployed: mockPanelsDeployed })
        });
      }
      if (url.includes("/commands/divert-power?groundStationId=1")) {
        return Promise.resolve({
          ok: true,
          json: () => Promise.resolve({ id: 6, activePowerSource: "FUEL", fuelLevel: 100 })
        });
      }
      if (url.includes("/commands/deploy-payload?groundStationId=1")) {
        return Promise.resolve({
          ok: true,
          json: () => Promise.resolve({ ...mockSatellites[0], payloadDeployed: true })
        });
      }
      return Promise.reject(new Error("Unknown API Endpoint: " + url));
    });
  });

  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
    localStorage.clear();
    window.history.replaceState(null, "", "/");
    // Restore the original WebSocket
    global.WebSocket = originalWebSocket;
  });

  test("Simulation speed sends a backend command and confirms the selected speed", async () => {
    renderMissionControl();
    
    await waitFor(() => expect(screen.getByRole("button", { name: "1×" })).toHaveAttribute("aria-pressed", "true"));
    fireEvent.click(screen.getByRole("button", { name: "10×" }));
    await waitFor(() => expect(screen.getByRole("button", { name: "10×" })).toHaveAttribute("aria-pressed", "true"));
    
    expect(global.fetch).toHaveBeenCalledWith(expect.stringContaining("/api/simulation/speed"),
      expect.objectContaining({ method: "PUT", body: JSON.stringify({ speedMultiplier: 10 }) }));
  });

  test("Divert Power switches the selected satellite to fuel", async () => {
    renderMissionControl();

    const divertPowerButton = await screen.findByRole("button", { name: "DIVERT POWER" });
    await waitFor(() => expect(divertPowerButton).toBeEnabled());
    fireEvent.click(divertPowerButton);

    await waitFor(() => expect(screen.getByText("FUEL")).toBeInTheDocument());
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/satellites/6/commands/divert-power?groundStationId=1"),
      expect.objectContaining({ method: "PUT" })
    );
  });

  test("Failed speed commands show an error and preserve the confirmed speed", async () => {
    renderMissionControl();
    
    await waitFor(() => expect(screen.getByRole("button", { name: "1×" })).toHaveAttribute("aria-pressed", "true"));
    global.fetch.mockResolvedValueOnce({ ok: false });
    fireEvent.click(screen.getByRole("button", { name: "2×" }));
    await waitFor(() => expect(screen.getByRole("alert")).toHaveTextContent("Unable to change simulation speed"));
    
    expect(screen.getByRole("button", { name: "1×" })).toHaveAttribute("aria-pressed", "true");
  });

  test("Change Mode and Log Out are available in the pause menu", async () => {
    const fetchApi = global.fetch.getMockImplementation();
    global.fetch.mockImplementation((url, options) => {
      if (url.endsWith("/api/simulation/pause")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve({ paused: true }) });
      }
      return fetchApi(url, options);
    });

    renderMissionControl();
    expect(screen.getByText("ASTRA MISSION CONTROL")).toBeInTheDocument();
    expect(screen.getByTestId("mock-viewer")).toBeInTheDocument();
    fireEvent.click(await screen.findByRole("button", { name: "Open settings" }));
    expect(await screen.findByRole("button", { name: "CHANGE MODE" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "LOG OUT" })).toBeInTheDocument();
  });

  test("Change Mode ends the session and opens mode selection", async () => {
    window.history.replaceState(null, "", "/mission-control");
    localStorage.setItem("astra_token", "test-token");
    localStorage.setItem("astra_session_id", "test-session");
    localStorage.setItem("astra_mode", "FREE_PLAY");
    global.fetch.mockImplementation((url, options) => {
      if (url.endsWith("/api/simulation/sessions/end")) {
        return Promise.resolve({ ok: true, status: 204, text: () => Promise.resolve("") });
      }
      if (url.endsWith("/api/simulation/pause")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve({ paused: true }) });
      }
      return Promise.reject(new Error("Unknown API Endpoint: " + url));
    });
    renderMissionControl();
    fireEvent.click(await screen.findByRole("button", { name: "Open settings" }));
    const changeModeButtons = await screen.findAllByRole("button", { name: "CHANGE MODE" });
    fireEvent.click(changeModeButtons[changeModeButtons.length - 1]);
    expect(screen.getByRole("alertdialog")).toHaveTextContent("Changing mode will end this session and clear all data");
    expect(global.fetch).not.toHaveBeenCalledWith(
      expect.stringContaining("/api/simulation/sessions/end"),
      expect.anything()
    );
    fireEvent.click(screen.getByRole("button", { name: "END SESSION" }));

    await waitFor(() => expect(window.location.pathname).toBe("/mode-selection"));
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/simulation/sessions/end"),
      expect.objectContaining({ method: "POST" })
    );
    expect(localStorage.getItem("astra_session_id")).toBeNull();
    expect(localStorage.getItem("astra_mode")).toBeNull();
  });

  test("Back ends the session and opens mode selection", async () => {
    window.history.replaceState(null, "", "/mission-control");
    localStorage.setItem("astra_token", "test-token");
    localStorage.setItem("astra_session_id", "test-session");
    localStorage.setItem("astra_mode", "FREE_PLAY");
    const fetchApi = global.fetch.getMockImplementation();
    global.fetch.mockImplementation((url, options) => {
      if (url.endsWith("/api/simulation/sessions/end")) {
        return Promise.resolve({ ok: true, status: 204, text: () => Promise.resolve("") });
      }
      return fetchApi(url, options);
    });
    renderMissionControl();
    fireEvent.click(await screen.findByRole("button", { name: "← BACK" }));
    expect(global.fetch).not.toHaveBeenCalledWith(
      expect.stringContaining("/api/simulation/sessions/end"),
      expect.anything()
    );
    fireEvent.click(screen.getByRole("button", { name: "END SESSION" }));

    await waitFor(() => expect(window.location.pathname).toBe("/mode-selection"));
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/simulation/sessions/end"),
      expect.objectContaining({ method: "POST" })
    );
    expect(localStorage.getItem("astra_session_id")).toBeNull();
    expect(localStorage.getItem("astra_mode")).toBeNull();
  });

  test("Cancelling Change Mode keeps the session and the pause menu open", async () => {
    localStorage.setItem("astra_token", "test-token");
    localStorage.setItem("astra_session_id", "test-session");
    localStorage.setItem("astra_mode", "FREE_PLAY");
    window.history.replaceState(null, "", "/mission-control");
    renderMissionControl();
    fireEvent.click(await screen.findByRole("button", { name: "Open settings" }));
    fireEvent.click(await screen.findByRole("button", { name: "CHANGE MODE" }));
    fireEvent.click(screen.getByRole("button", { name: "CANCEL" }));

    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
    expect(screen.getByRole("dialog", { name: "Pause menu" })).toBeInTheDocument();
    expect(window.location.pathname).toBe("/mission-control");
    expect(global.fetch).not.toHaveBeenCalledWith(
      expect.stringContaining("/api/simulation/sessions/end"),
      expect.anything()
    );
  });

  test("Returning from an asset screen opens the settings menu", async () => {
    window.history.replaceState(null, "", "/mission-control?scenario=freeplay&settings=open");
    renderMissionControl();

    expect(await screen.findByRole("dialog", { name: "Pause menu" })).toBeInTheDocument();
    expect(window.location.search).toBe("?scenario=freeplay");
  });

  test("Cancelling Back keeps the session running", async () => {
    window.history.replaceState(null, "", "/mission-control");
    localStorage.setItem("astra_token", "test-token");
    localStorage.setItem("astra_session_id", "test-session");
    localStorage.setItem("astra_mode", "FREE_PLAY");
    renderMissionControl();

    fireEvent.click(await screen.findByRole("button", { name: "← BACK" }));
    expect(screen.getByRole("alertdialog")).toHaveTextContent("end this session and clear all data");
    fireEvent.click(screen.getByRole("button", { name: "CANCEL" }));

    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
    expect(window.location.pathname).toBe("/mission-control");
    expect(global.fetch).not.toHaveBeenCalledWith(
      expect.stringContaining("/api/simulation/sessions/end"),
      expect.anything()
    );
    expect(localStorage.getItem("astra_session_id")).toBe("test-session");
  });

  test("Log Out clears the session and opens the login page", async () => {
    localStorage.setItem("astra_token", "test-token");
    localStorage.setItem("astra_session_id", "test-session");
    localStorage.setItem("astra_mode", "FREE_PLAY");
    const fetchApi = global.fetch.getMockImplementation();
    global.fetch.mockImplementation((url, options) => {
      if (url.endsWith("/api/simulation/pause")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve({ paused: true }) });
      }
      return fetchApi(url, options);
    });

    renderMissionControl();
    fireEvent.click(await screen.findByRole("button", { name: "Open settings" }));
    const logoutButtons = await screen.findAllByRole("button", { name: "LOG OUT" });
    fireEvent.click(logoutButtons[logoutButtons.length - 1]);

    await waitFor(() => expect(window.location.pathname).toBe("/login"));
    expect(localStorage.getItem("astra_token")).toBeNull();
    expect(localStorage.getItem("astra_session_id")).toBeNull();
    expect(localStorage.getItem("astra_mode")).toBeNull();
  });

  test("Frontend successfully fetches and displays satellite and ground station data on load", async () => {
    renderMissionControl();

    await waitFor(() => {
      expect(screen.getByText("Johnson Space Center")).toBeInTheDocument();
    });

    // We now await the WebSocket data to populate the UI
    await waitFor(() => {
      expect(screen.getByText("STARLINK-1001")).toBeInTheDocument();
    });
    
    expect(screen.getByText("7,585.76 m/s")).toBeInTheDocument();
    expect(screen.getByText("560,127.18 m")).toBeInTheDocument();
  });

  test("API is called and dashboard updates when TOGGLE SOLAR PANELS is clicked", async () => {
    renderMissionControl();

    await waitFor(() => expect(screen.getByText("STARLINK-1001")).toBeInTheDocument());

    // First click deploys panels from their initial retracted state.
    const toggleBtn = screen.getByText("TOGGLE SOLAR PANELS");
    fireEvent.click(toggleBtn);

    await waitFor(() => {
      expect(global.fetch).toHaveBeenCalledWith(
        expect.stringContaining("/api/satellites/6/commands/toggle-solar-panels?groundStationId=1"),
        expect.objectContaining({ method: "PUT" })
      );
      expect(screen.getByText("DEPLOYED")).toBeInTheDocument();
    });

    // The returned server state is reflected after the second toggle.
    fireEvent.click(toggleBtn);

    await waitFor(() => {
      expect(global.fetch).toHaveBeenCalledWith(
        expect.stringContaining("/api/satellites/6/commands/toggle-solar-panels?groundStationId=1"),
        expect.objectContaining({ method: "PUT" })
      );
      expect(screen.getByText("RETRACTED")).toBeInTheDocument();
    });
  });

  test("API is called and dashboard updates when DEPLOY PAYLOAD is clicked", async () => {
    renderMissionControl();

    const alertSpy = vi.spyOn(window, 'alert').mockImplementation(() => {});

    await waitFor(() => expect(screen.getByText("STARLINK-1001")).toBeInTheDocument());

    expect(screen.getByText("SECURED")).toBeInTheDocument();

    // Releases the payload
    const deployBtn = screen.getByText("RELEASE PAYLOAD");
    fireEvent.click(deployBtn);

    await waitFor(() => {
      expect(global.fetch).toHaveBeenCalledWith(
        expect.stringContaining("/api/satellites/6/commands/deploy-payload?groundStationId=1"),
        expect.objectContaining({ method: "PUT" })
      );
      expect(screen.getByText("RELEASED")).toBeInTheDocument();
    });

    // Makes sure you can't un-release the payload
    fireEvent.click(deployBtn);

    expect(alertSpy).toHaveBeenCalledWith("Payload has already been released.");

    alertSpy.mockRestore();
  });

  test("Scenario #1 shows the briefing and launches a satellite from the scenario's launch site", async () => {
    window.history.replaceState(null, "", "/mission-control?scenario=1");
    renderMissionControl();

    await waitFor(() => expect(screen.getByText("Kennedy Launch: Atlantic Payload Drop")).toBeInTheDocument());
    expect(screen.getByText("NOT LAUNCHED")).toBeInTheDocument();
    const scenarioSelect = screen.getByLabelText("SELECT SCENARIO");
    expect(scenarioSelect).toHaveValue("1");
    expect(scenarioSelect.querySelectorAll("option")).toHaveLength(1);
    expect(screen.getByRole("option", { name: "Scenario #1: Kennedy Launch: Atlantic Payload Drop" })).toBeInTheDocument();
    await waitFor(() => expect(screen.getByText("STARLINK-1001")).toBeInTheDocument());

    fireEvent.click(screen.getByText("LAUNCH FROM KENNEDY SPACE CENTER"));

    await waitFor(() => expect(screen.getByText("Time Remaining:")).toBeInTheDocument());
    const launchCall = global.fetch.mock.calls.find(([url, options]) => url.endsWith("/api/satellites") && options?.method === "POST");
    expect(JSON.parse(launchCall[1].body)).toMatchObject({ launchSite: "Kennedy Space Center", scenarioId: 1 });
    expect(screen.queryByText("LAUNCH FROM KENNEDY SPACE CENTER")).not.toBeInTheDocument();
    expect(screen.getByLabelText("SELECT SCENARIO")).toBeDisabled();
  });

  test("Free play does not load a scenario", async () => {
    window.history.replaceState(null, "", "/mission-control?scenario=freeplay");
    renderMissionControl();

    await waitFor(() => expect(screen.getByText("STARLINK-1001")).toBeInTheDocument());
    expect(screen.queryByText("MISSION BRIEFING")).not.toBeInTheDocument();
    expect(global.fetch).not.toHaveBeenCalledWith(expect.stringContaining("/api/scenarios"));
  });
});
