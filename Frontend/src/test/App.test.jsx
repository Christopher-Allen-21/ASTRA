import { describe, test, expect, vi, beforeEach, afterEach } from "vitest";
import { render, screen, fireEvent, waitFor } from "@testing-library/react";
import "@testing-library/jest-dom";
import App from "../App";

// Mock CSS, resium, cesium, pause button, and some satellite and ground station data
// Testing doesn't support webGL which is why cesium and resium have to be mocked
// We are mocking satellite and ground station data so we don't have to use the prod database

vi.mock("cesium/Build/Cesium/Widgets/widgets.css", () => ({}));

vi.mock("resium", () => ({
  Viewer: ({ children }) => <div data-testid="mock-viewer">{children}</div>,
  Entity: ({ children, name }) => <div data-testid="mock-entity" data-name={name}>{children}</div>,
  BillboardGraphics: () => <div data-testid="mock-billboard" />,
  ModelGraphics: () => <div data-testid="mock-model" />,
}));

vi.mock("cesium", () => ({
  Cartesian3: { fromDegrees: vi.fn() },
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

describe("App Component - Astra Mission Control", () => {
  beforeEach(() => {
    // Reset global fetch mock before each test
    global.fetch = vi.fn((url) => {
      if (url.includes("/api/satellites") && !url.includes("/commands")) {
        return Promise.resolve({ json: () => Promise.resolve(mockSatellites) });
      }
      if (url.includes("/api/ground-stations")) {
        return Promise.resolve({ json: () => Promise.resolve(mockGroundStations) });
      }
      if (url.includes("/commands/toggle-solar-panels")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve({ status: "success" }) });
      }
      if (url.includes("/commands/deploy-payload")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve({ status: "success" }) });
      }
      return Promise.reject(new Error("Unknown API Endpoint"));
    });
  });

  afterEach(() => {
    vi.clearAllMocks();
  });

  test("renders header and loading state without crashing", () => {
    render(<App />);
    expect(screen.getByText("ASTRA MISSION CONTROL")).toBeInTheDocument();
    expect(screen.getByTestId("mock-viewer")).toBeInTheDocument();
  });

  test("fetches and displays satellite and ground station data on mount", async () => {
    render(<App />);

    await waitFor(() => {
      expect(screen.getByText("Johnson Space Center")).toBeInTheDocument();
    });

    expect(screen.getByText("STARLINK-1001")).toBeInTheDocument();
    expect(screen.getByText(/7585.76 km\/s/i)).toBeInTheDocument();
    expect(screen.getByText(/560127.18 km/i)).toBeInTheDocument();
  });

  test("calls the API when TOGGLE SOLAR PANELS is clicked", async () => {
    render(<App />);

    await waitFor(() => expect(screen.getByText("STARLINK-1001")).toBeInTheDocument());

    const toggleBtn = screen.getByText("TOGGLE SOLAR PANELS");
    fireEvent.click(toggleBtn);

    await waitFor(() => {
      expect(global.fetch).toHaveBeenCalledWith(
        expect.stringContaining("/api/satellites/6/commands/toggle-solar-panels"),
        expect.objectContaining({ method: "PUT" })
      );
    });
  });

  test("calls the API and updates state when DEPLOY PAYLOAD is clicked", async () => {
    render(<App />);

    await waitFor(() => expect(screen.getByText("STARLINK-1001")).toBeInTheDocument());

    expect(screen.getByText("SECURED")).toBeInTheDocument();

    const deployBtn = screen.getByText("RELEASE PAYLOAD");
    fireEvent.click(deployBtn);

    await waitFor(() => {
      expect(global.fetch).toHaveBeenCalledWith(
        expect.stringContaining("/api/satellites/6/commands/deploy-payload"),
        expect.objectContaining({ method: "PUT" })
      );
    });

    await waitFor(() => {
      expect(screen.getByText("RELEASED")).toBeInTheDocument();
    });
  });

  test("prevents releasing payload if it has already been released", async () => {
    // Override fetch to start with an already released payload
    global.fetch = vi.fn((url) => {
      if (url.includes("/api/satellites") && !url.includes("/commands")) {
        return Promise.resolve({
          json: () => Promise.resolve([{ ...mockSatellites[0], payloadDeployed: true }])
        });
      }
      return Promise.resolve({ json: () => Promise.resolve([]) });
    });

    const consoleWarnSpy = vi.spyOn(console, 'warn').mockImplementation(() => {});
    
    render(<App />);
    await waitFor(() => expect(screen.getByText("STARLINK-1001")).toBeInTheDocument());

    const deployBtn = screen.getByText("RELEASE PAYLOAD");
    fireEvent.click(deployBtn);

    expect(consoleWarnSpy).toHaveBeenCalledWith("Payload has already been released.");
    
    const putCalls = global.fetch.mock.calls.filter(call => call[1]?.method === "PUT");
    expect(putCalls.length).toBe(0);

    consoleWarnSpy.mockRestore();
  });
});