import React from "react";
import { describe, test, expect, vi, beforeEach, afterEach } from "vitest";
import { cleanup, render, screen, fireEvent, waitFor } from "@testing-library/react";
import "@testing-library/jest-dom";
import MissionControl from "../pages/MissionControl";
import { AuthProvider } from "../context/AuthContext";

const mockMapState = vi.hoisted(() => ({
  graticules: [],
  orbitCollections: [],
  cesiumViewer: null
}));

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
  Viewer: React.forwardRef(({ children }, ref) => {
    if (!mockMapState.cesiumViewer) {
      mockMapState.cesiumViewer = {
        scene: {
          screenSpaceCameraController: {},
          primitives: {
            add: vi.fn(collection => {
              mockMapState.orbitCollections.push(collection);
              return collection;
            }),
            remove: vi.fn()
          },
          preRender: {
            addEventListener: vi.fn(),
            removeEventListener: vi.fn()
          }
        },
        screenSpaceEventHandler: {
          removeInputAction: vi.fn()
        },
        selectedEntityChanged: {
          addEventListener: vi.fn(),
          removeEventListener: vi.fn()
        },
        entities: {
          getById: vi.fn()
        },
        camera: {
          lookAtTransform: vi.fn()
        },
        clock: { currentTime: {} },
        isDestroyed: () => false
      };
    }
    React.useImperativeHandle(ref, () => ({
      cesiumElement: mockMapState.cesiumViewer
    }), []);

    return <div data-testid="mock-viewer">{children}</div>;
  }),
  Entity: ({ children, name }) => <div data-testid="mock-entity" data-name={name}>{children}</div>,
  BillboardGraphics: () => <div data-testid="mock-billboard" />,
  EllipseGraphics: () => <div data-testid="mock-ellipse" />,
  ModelGraphics: () => <div data-testid="mock-model" />,
}));

vi.mock("cesium-graticule", () => ({
  default: class MockGraticule {
    constructor() {
      this.visible = true;
      this.isDestroyed = false;
      this.destory = vi.fn(() => {
        this.isDestroyed = true;
      });
      mockMapState.graticules.push(this);
    }
  }
}));

vi.mock("cesium", () => ({
  buildModuleUrl: vi.fn(),
  Cartesian3: class MockCartesian3 {
    static fromDegrees = vi.fn(() => new MockCartesian3());
  },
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
  Ellipsoid: { WGS84: { minimumRadius: 6356752 } },
  Matrix4: class MockMatrix4 {
    static IDENTITY = new MockMatrix4();
  },
  Transforms: {
    eastNorthUpToFixedFrame: vi.fn()
  },
  PolylineCollection: class MockPolylineCollection {
    constructor() {
      this.show = true;
    }
  },
  ScreenSpaceEventType: {
    LEFT_DOUBLE_CLICK: "LEFT_DOUBLE_CLICK"
  },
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
    mockMapState.graticules.length = 0;
    mockMapState.orbitCollections.length = 0;
    mockMapState.cesiumViewer = null;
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

  // Simulation speed related tests
  test("Changing the simulation speed changes the simulation speed in the backend", async () => {
    renderMissionControl();
    
    await waitFor(() => expect(screen.getByRole("button", { name: "1×" })).toHaveAttribute("aria-pressed", "true"));
    fireEvent.click(screen.getByRole("button", { name: "10×" }));
    await waitFor(() => expect(screen.getByRole("button", { name: "10×" })).toHaveAttribute("aria-pressed", "true"));
    
    expect(global.fetch).toHaveBeenCalledWith(expect.stringContaining("/api/simulation/speed"),
      expect.objectContaining({ method: "PUT", body: JSON.stringify({ speedMultiplier: 10 }) }));
  });

  test("When changing the simulation speed fails, an error message is displayed and the current speed is preserved", async () => {
    renderMissionControl();
    
    await waitFor(() => expect(screen.getByRole("button", { name: "1×" })).toHaveAttribute("aria-pressed", "true"));
    global.fetch.mockResolvedValueOnce({ ok: false });
    fireEvent.click(screen.getByRole("button", { name: "2×" }));
    await waitFor(() => expect(screen.getByRole("alert")).toHaveTextContent("Unable to change simulation speed"));
    
    expect(screen.getByRole("button", { name: "1×" })).toHaveAttribute("aria-pressed", "true");
  });

  test("Clicking the pause simulation button sends a backend command and confirms the paused state", async () => {
    renderMissionControl();

    const pauseButton = await screen.findByRole("button", { name: "Pause" });
    expect(pauseButton).toHaveAttribute("aria-pressed", "false");

    fireEvent.click(pauseButton);

    await waitFor(() => {
      expect(global.fetch).toHaveBeenCalledWith(
        expect.stringContaining("/api/simulation/pause"),
        expect.objectContaining({
          method: "POST",
          body: JSON.stringify({ paused: true })
        })
      );
      expect(screen.getByRole("button", { name: "Resume" })).toHaveAttribute("aria-pressed", "true");
    });
  });

  // Command related tests
  test("API is called and dashboard updates when DIVERT POWER is clicked", async () => {
    renderMissionControl();

    const nonActivePowerSource = mockSatellites[0].activePowerSource === "BATTERY" ? "FUEL" : "BATTERY";

    const divertPowerButton = await screen.findByRole("button", { name: "DIVERT POWER" });
    
    await waitFor(() => expect(divertPowerButton).toBeEnabled());
    fireEvent.click(divertPowerButton);

    await waitFor(() => expect(screen.getByText(nonActivePowerSource)).toBeInTheDocument());
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/satellites/6/commands/divert-power?groundStationId=1"),
      expect.objectContaining({ method: "PUT" })
    );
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

  // Settings related tests
  test("Clicking the settings button opens the settings menu and pauses the simulation", async () => {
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
    
    // Check that the simulation is paused after opening the settings menu
    await waitFor(() => expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/simulation/pause"),
      expect.objectContaining({ method: "POST" })
    ));

    expect(await screen.findByRole("button", { name: "CHANGE MODE" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "LOG OUT" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "RESUME" })).toBeInTheDocument();

  });

  test("Clicking change mode and ending the session opens the mode selection page", async () => {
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
  
  test("Clicking change mode and cancelling ending the session keeps the session and the settings menu open", async () => {
    localStorage.setItem("astra_token", "test-token");
    localStorage.setItem("astra_session_id", "test-session");
    localStorage.setItem("astra_mode", "FREE_PLAY");
    window.history.replaceState(null, "", "/mission-control");
    renderMissionControl();
    fireEvent.click(await screen.findByRole("button", { name: "Open settings" }));
    fireEvent.click(await screen.findByRole("button", { name: "CHANGE MODE" }));
    fireEvent.click(screen.getByRole("button", { name: "CANCEL" }));

    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
    expect(screen.getByRole("dialog", { name: "Settings menu" })).toBeInTheDocument();
    expect(window.location.pathname).toBe("/mission-control");
    expect(global.fetch).not.toHaveBeenCalledWith(
      expect.stringContaining("/api/simulation/sessions/end"),
      expect.anything()
    );
  });

  // test("Clicking the back button from an asset screen opens the settings menu", async () => {
  //   window.history.replaceState(null, "", "/mission-control?scenario=freeplay&settings=open");
  //   renderMissionControl();

  //   expect(await screen.findByRole("dialog", { name: "Settings menu" })).toBeInTheDocument();
  //   expect(window.location.search).toBe("?scenario=freeplay");
  // });
  
  test("Clicking the log out button clears the session and opens the login page", async () => {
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

  test("Clicking the resume button closes the settings menu and resumes the simulation", async () => {
    const fetchApi = global.fetch.getMockImplementation();
    global.fetch.mockImplementation((url, options) => {
      if (url.endsWith("/api/simulation/pause")) {
        const paused = options?.method === "POST"
          ? JSON.parse(options.body).paused
          : false;
        return Promise.resolve({ ok: true, json: () => Promise.resolve({ paused }) });
      }
      return fetchApi(url, options);
    });

    renderMissionControl();

    fireEvent.click(await screen.findByRole("button", { name: "Open settings" }));
    expect(await screen.findByRole("dialog", { name: "Settings menu" })).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "RESUME" }));

    await waitFor(() => {
      expect(screen.queryByRole("dialog", { name: "Settings menu" })).not.toBeInTheDocument();
    });
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/simulation/pause"),
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ paused: false })
      })
    );
    await waitFor(() => {
      expect(screen.getByTestId("mock-pause-button")).toHaveTextContent("Pause");
    });
  });

  test("Clicking the latitude/longitude lines check box toggles the lines on the map", async () => {
    renderMissionControl();

    fireEvent.click(await screen.findByRole("button", { name: "Open settings" }));

    const latitudeLongitudeCheckbox = await screen.findByRole("checkbox", {
      name: "Latitude / Longitude Lines"
    });
    expect(latitudeLongitudeCheckbox).toBeChecked();

    await waitFor(() => expect(mockMapState.graticules).toHaveLength(1));
    expect(mockMapState.graticules[0].visible).toBe(true);

    fireEvent.click(latitudeLongitudeCheckbox);
    expect(latitudeLongitudeCheckbox).not.toBeChecked();
    await waitFor(() => expect(mockMapState.graticules[0].visible).toBe(false));

    fireEvent.click(latitudeLongitudeCheckbox);
    expect(latitudeLongitudeCheckbox).toBeChecked();
    await waitFor(() => expect(mockMapState.graticules[0].visible).toBe(true));
  });

  test("Clicking the satellite orbit lines check box toggles the orbit lines on the map", async () => {
    renderMissionControl();

    fireEvent.click(await screen.findByRole("button", { name: "Open settings" }));

    const satelliteOrbitCheckbox = await screen.findByRole("checkbox", {
      name: "Satellite Orbit Lines"
    });
    expect(satelliteOrbitCheckbox).toBeChecked();

    await waitFor(() => expect(mockMapState.orbitCollections).toHaveLength(1));
    expect(mockMapState.orbitCollections[0].show).toBe(true);

    fireEvent.click(satelliteOrbitCheckbox);
    expect(satelliteOrbitCheckbox).not.toBeChecked();
    await waitFor(() => expect(mockMapState.orbitCollections[0].show).toBe(false));

    fireEvent.click(satelliteOrbitCheckbox);
    expect(satelliteOrbitCheckbox).toBeChecked();
    await waitFor(() => expect(mockMapState.orbitCollections[0].show).toBe(true));
  });

  // Main page related tests
  test("The frontend successfully fetches and displays satellite and ground station data on load", async () => {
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

  test("Clicking the back button and ending the session opens mode selection", async () => {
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

  test("Clicking the back button and cancelling ending the session keeps the session running", async () => {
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

  // Scenario related tests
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

  // Free play related tests
  test("Free play does not load a scenario", async () => {
    window.history.replaceState(null, "", "/mission-control?scenario=freeplay");
    renderMissionControl();

    await waitFor(() => expect(screen.getByText("STARLINK-1001")).toBeInTheDocument());
    expect(screen.queryByText("MISSION BRIEFING")).not.toBeInTheDocument();
    expect(global.fetch).not.toHaveBeenCalledWith(expect.stringContaining("/api/scenarios"));
  });
});
