import React from "react";
import { describe, test, expect, vi, beforeEach, afterEach } from "vitest";
import { render, screen, fireEvent, waitFor } from "@testing-library/react";
import "@testing-library/jest-dom";
import MissionControl from "../pages/MissionControl";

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
  ModelGraphics: () => <div data-testid="mock-model" />,
}));

vi.mock("cesium", () => ({
  Cartesian3: { fromDegrees: vi.fn() },
  Color: {
    CYAN: { withAlpha: vi.fn(alpha => ({ alpha })) },
    GRAY: { withAlpha: vi.fn(alpha => ({ alpha })) },
    BLACK: { withAlpha: vi.fn(alpha => ({ alpha })) },
    TRANSPARENT: { withAlpha: vi.fn(alpha => ({ alpha })) }
  },
  EasingFunction: { QUADRATIC_IN: "QUADRATIC_IN" },
  HeadingPitchRange: vi.fn(),
  SceneTransforms: { worldToWindowCoordinates: vi.fn() },
  Math: { toRadians: vi.fn() },
}));

vi.mock("./components/pause-button", () => ({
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
    }
];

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

  beforeEach(() => {
    // Override the global WebSocket with our mock
    originalWebSocket = global.WebSocket;
    global.WebSocket = MockWebSocket;

    // Reset global fetch mock before each test
    global.fetch = vi.fn((url, options) => {
      if (url.includes("/api/simulation/speed")) {
        const speedMultiplier = options?.body ? JSON.parse(options.body).speedMultiplier : 1;
        return Promise.resolve({ ok: true, json: () => Promise.resolve({ speedMultiplier }) });
      }
      if (url.includes("/api/ground-stations")) {
        return Promise.resolve({ json: () => Promise.resolve(mockGroundStations) });
      }
      if (url.includes("/api/contacts/status")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve(null) });
      }
      if (url.includes("/commands/toggle-solar-panels?groundStationId=1")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve({ status: "success" }) });
      }
      if (url.includes("/commands/deploy-payload?groundStationId=1")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve({ status: "success" }) });
      }
      return Promise.reject(new Error("Unknown API Endpoint: " + url));
    });
  });

  afterEach(() => {
    vi.clearAllMocks();
    // Restore the original WebSocket
    global.WebSocket = originalWebSocket;
  });

  test("Simulation speed sends a backend command and confirms the selected speed", async () => {
    render(<MissionControl />);
    
    await waitFor(() => expect(screen.getByRole("button", { name: "1×" })).toHaveAttribute("aria-pressed", "true"));
    fireEvent.click(screen.getByRole("button", { name: "10×" }));
    await waitFor(() => expect(screen.getByRole("button", { name: "10×" })).toHaveAttribute("aria-pressed", "true"));
    
    expect(global.fetch).toHaveBeenCalledWith(expect.stringContaining("/api/simulation/speed"),
      expect.objectContaining({ method: "PUT", body: JSON.stringify({ speedMultiplier: 10 }) }));
  });

  test("Failed speed commands show an error and preserve the confirmed speed", async () => {
    render(<MissionControl />);
    
    await waitFor(() => expect(screen.getByRole("button", { name: "1×" })).toHaveAttribute("aria-pressed", "true"));
    global.fetch.mockResolvedValueOnce({ ok: false });
    fireEvent.click(screen.getByRole("button", { name: "2×" }));
    await waitFor(() => expect(screen.getByRole("alert")).toHaveTextContent("Unable to change simulation speed"));
    
    expect(screen.getByRole("button", { name: "1×" })).toHaveAttribute("aria-pressed", "true");
  });

  test("Header is rendered and site loads without crashing", () => {
    render(<MissionControl />);
    expect(screen.getByText("ASTRA MISSION CONTROL")).toBeInTheDocument();
    expect(screen.getByTestId("mock-viewer")).toBeInTheDocument();
  });

  test("Frontend successfully fetches and displays satellite and ground station data on load", async () => {
    render(<MissionControl />);

    await waitFor(() => {
      expect(screen.getByText("Johnson Space Center")).toBeInTheDocument();
    });

    // We now await the WebSocket data to populate the UI
    await waitFor(() => {
      expect(screen.getByText("STARLINK-1001")).toBeInTheDocument();
    });
    
    expect(screen.getByText("7585.76 km/s")).toBeInTheDocument();
    expect(screen.getByText("560127.18 km")).toBeInTheDocument();
  });

  test("API is called and dashboard updates when TOGGLE SOLAR PANELS is clicked", async () => {
    render(<MissionControl />);

    await waitFor(() => expect(screen.getByText("STARLINK-1001")).toBeInTheDocument());

    // First click to retract solar panels
    const toggleBtn = screen.getByText("TOGGLE SOLAR PANELS");
    fireEvent.click(toggleBtn);

    await waitFor(() => {
      expect(global.fetch).toHaveBeenCalledWith(
        expect.stringContaining("/api/satellites/6/commands/toggle-solar-panels?groundStationId=1"),
        expect.objectContaining({ method: "PUT" })
      );
      expect(screen.getByText("RETRACTED")).toBeInTheDocument();
    });

    // Second click to deploy solar panels
    fireEvent.click(toggleBtn);

    await waitFor(() => {
      expect(global.fetch).toHaveBeenCalledWith(
        expect.stringContaining("/api/satellites/6/commands/toggle-solar-panels?groundStationId=1"),
        expect.objectContaining({ method: "PUT" })
      );
      expect(screen.getByText("DEPLOYED")).toBeInTheDocument();
    });
  });

  test("API is called and dashboard updates when DEPLOY PAYLOAD is clicked", async () => {
    render(<MissionControl />);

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
});