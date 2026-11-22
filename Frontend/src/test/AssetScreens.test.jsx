import React from "react";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import "@testing-library/jest-dom";
import MissionControl from "../pages/MissionControl";
import { AuthProvider } from "../context/AuthContext";

const mockCesiumViewer = vi.hoisted(() => ({
  cesiumViewer: null
}));

const mockAssetDatabase = vi.hoisted(() => ({
  satellites: [],
  groundStations: []
}));

class MockAssetWebSocket {
  constructor(url) {
    this.url = url;
    setTimeout(() => {
      if (this.onopen) this.onopen();
      if (this.onmessage) {
        this.onmessage({
          data: JSON.stringify({
            type: "orbital.telemetry",
            satellites: mockAssetDatabase.satellites,
            speedMultiplier: 1
          })
        });
      }
    }, 10);
  }
  close() {}
}

vi.mock("cesium/Build/Cesium/Widgets/widgets.css", () => ({}));

vi.mock("resium", () => ({
  Viewer: React.forwardRef(({ children }, ref) => {
    if (!mockCesiumViewer.cesiumViewer) {
      mockCesiumViewer.cesiumViewer = {
        scene: {
          screenSpaceCameraController: {},
          primitives: {
            add: vi.fn(collection => collection),
            remove: vi.fn()
          },
          preRender: {
            addEventListener: vi.fn(),
            removeEventListener: vi.fn()
          }
        },
        screenSpaceEventHandler: { removeInputAction: vi.fn() },
        selectedEntityChanged: {
          addEventListener: vi.fn(),
          removeEventListener: vi.fn()
        },
        entities: { getById: vi.fn() },
        camera: { lookAtTransform: vi.fn() },
        clock: { currentTime: {} },
        isDestroyed: () => false
      };
    }
    React.useImperativeHandle(ref, () => ({
      cesiumElement: mockCesiumViewer.cesiumViewer
    }), []);
    return <div data-testid="mock-viewer">{children}</div>;
  }),
  Entity: ({ children, name }) => <div data-testid="mock-entity" data-name={name}>{children}</div>,
  BillboardGraphics: () => <div data-testid="mock-billboard" />,
  EllipseGraphics: () => <div data-testid="mock-ellipse" />,
  ModelGraphics: () => <div data-testid="mock-model" />
}));

vi.mock("cesium-graticule", () => ({
  default: class MockGraticule {
    constructor() {
      this.visible = true;
      this.isDestroyed = false;
      this.destory = vi.fn();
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
  Ellipsoid: { WGS84: { minimumRadius: 6356752 } },
  Matrix4: class MockMatrix4 {
    static IDENTITY = new MockMatrix4();
  },
  Transforms: { eastNorthUpToFixedFrame: vi.fn() },
  SceneTransforms: { worldToWindowCoordinates: vi.fn() },
  ScreenSpaceEventType: { LEFT_DOUBLE_CLICK: "LEFT_DOUBLE_CLICK" },
  PolylineCollection: class MockPolylineCollection {
    constructor() {
      this.show = true;
    }
  },
  Math: { toRadians: vi.fn() }
}));

vi.mock("../components/PauseButton", () => ({
  default: ({ isPaused, onToggle }) => (
    <button data-testid="mock-pause-button" onClick={() => onToggle(!isPaused)}>
      {isPaused ? "Resume" : "Pause"}
    </button>
  )
}));

const assetScreens = [
  ["/create-satellite", "Create Satellite"],
  ["/delete-satellite", "Delete Satellite"],
  ["/create-ground-station", "Create Ground Station"],
  ["/delete-ground-station", "Delete Ground Station"]
];

describe("Asset screen navigation", () => {
  beforeEach(() => {
    mockCesiumViewer.cesiumViewer = null;
    mockAssetDatabase.satellites = [];
    mockAssetDatabase.groundStations = [];
    global.WebSocket = MockAssetWebSocket;
    window.alert = vi.fn();
    localStorage.setItem("astra_mode", "FREE_PLAY");
    global.fetch = vi.fn((url, options = {}) => {
      if (url.includes("/api/simulation/speed")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve({ speedMultiplier: 1 }) });
      }
      if (url.includes("/api/simulation/pause")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve({ paused: false }) });
      }
      if (url.includes("/api/scenarios")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve([]) });
      }
      if (url.endsWith("/api/satellites") && options.method === "POST") {
        const body = JSON.parse(options.body);
        const invalidSatelliteField =
          !String(body.name ?? "").trim() ? "name" :
          !Number.isFinite(Number(body.mass)) || Number(body.mass) <= 0 ? "mass" :
          !Number.isFinite(Number(body.batteryLevel)) || Number(body.batteryLevel) < 1 || Number(body.batteryLevel) > 100 ? "batteryLevel" :
          !String(body.launchSite ?? "").trim() ? "launchSite" :
          !["LEO", "MEO", "GEO", "ABOVE_GEO", "CUSTOM"].includes(body.orbitAltitudeType) ? "orbitAltitudeType" :
          !["EQUATORIAL", "INCLINED", "POLAR", "SUN_SYNCHRONOUS", "HIGHLY_ELLIPTICAL", "CUSTOM"].includes(body.orbitPathType) ? "orbitPathType" :
          body.orbitAltitudeType === "CUSTOM" && (!Number.isFinite(Number(body.semiMajorAxis)) || Number(body.semiMajorAxis) <= 6378137) ? "semiMajorAxis" :
          body.orbitPathType === "CUSTOM" && (!Number.isFinite(Number(body.eccentricity)) || Number(body.eccentricity) < 0 || Number(body.eccentricity) >= 1) ? "eccentricity" :
          body.orbitPathType === "CUSTOM" && (!Number.isFinite(Number(body.inclination)) || Number(body.inclination) < 0 || Number(body.inclination) > 180) ? "inclination" :
          body.orbitPathType === "CUSTOM" && (!Number.isFinite(Number(body.argumentOfPerigee)) || Number(body.argumentOfPerigee) < 0 || Number(body.argumentOfPerigee) >= 360) ? "argumentOfPerigee" :
          body.orbitPathType === "CUSTOM" && (!Number.isFinite(Number(body.raan)) || Number(body.raan) < 0 || Number(body.raan) >= 360) ? "raan" :
          body.orbitPathType === "CUSTOM" && (!Number.isFinite(Number(body.meanAnomaly)) || Number(body.meanAnomaly) < 0 || Number(body.meanAnomaly) >= 360) ? "meanAnomaly" :
          null;
        if (invalidSatelliteField) {
          return Promise.resolve({
            ok: false,
            status: 400,
            statusText: "Bad Request",
            text: () => Promise.resolve(`Invalid satellite ${invalidSatelliteField}`)
          });
        }
        const satellite = {
          id: mockAssetDatabase.satellites.length + 1,
          altitude: 560000,
          latitude: 45,
          longitude: -95,
          solarPanelsDeployed: false,
          payloadDeployed: false,
          orbitAltitudeType: body.orbitAltitudeType,
          orbitPathType: body.orbitPathType,
          activePowerSource: "BATTERY",
          ...body
        };
        mockAssetDatabase.satellites.push(satellite);
        return Promise.resolve({ ok: true, json: () => Promise.resolve(satellite) });
      }
      if (/\/api\/satellites\/\d+$/.test(url) && options.method === "DELETE") {
        const id = Number(url.match(/\/api\/satellites\/(\d+)$/)[1]);
        mockAssetDatabase.satellites = mockAssetDatabase.satellites.filter(satellite => satellite.id !== id);
        return Promise.resolve({ ok: true, status: 204, text: () => Promise.resolve("") });
      }
      if (url.endsWith("/api/satellites")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve(mockAssetDatabase.satellites) });
      }
      if (url.endsWith("/api/ground-stations") && options.method === "POST") {
        const body = JSON.parse(options.body);
        const invalidGroundStationField =
          !String(body.name ?? "").trim() ? "name" :
          !Number.isFinite(Number(body.latitude)) || Number(body.latitude) < -90 || Number(body.latitude) > 90 ? "latitude" :
          !Number.isFinite(Number(body.longitude)) || Number(body.longitude) < -180 || Number(body.longitude) > 180 ? "longitude" :
          body.altitude === null || !Number.isFinite(Number(body.altitude)) || Number(body.altitude) < 0 ? "altitude" :
          null;
        if (invalidGroundStationField) {
          return Promise.resolve({
            ok: false,
            status: 400,
            statusText: "Bad Request",
            text: () => Promise.resolve(`Invalid ground station ${invalidGroundStationField}`)
          });
        }
        const station = { id: mockAssetDatabase.groundStations.length + 1, ...body };
        mockAssetDatabase.groundStations.push(station);
        return Promise.resolve({ ok: true, json: () => Promise.resolve(station) });
      }
      if (/\/api\/ground-stations\/\d+$/.test(url) && options.method === "DELETE") {
        const id = Number(url.match(/\/api\/ground-stations\/(\d+)$/)[1]);
        mockAssetDatabase.groundStations = mockAssetDatabase.groundStations.filter(station => station.id !== id);
        return Promise.resolve({ ok: true, status: 204, text: () => Promise.resolve("") });
      }
      if (url.endsWith("/api/ground-stations")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve(mockAssetDatabase.groundStations) });
      }
      if (url.includes("/api/contacts/status")) {
        return Promise.resolve({ ok: true, json: () => Promise.resolve(null) });
      }
      return Promise.resolve({ ok: true, json: () => Promise.resolve([]) });
    });
  });

  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
    localStorage.clear();
    window.history.replaceState(null, "", "/");
  });

  test.each(assetScreens)("Clicking the back button from the %s screen opens the settings menu", async (assetPath, heading) => {
    window.history.replaceState(
      null,
      "",
      `${assetPath}?returnTo=${encodeURIComponent("/mission-control?scenario=freeplay")}`
    );

    const rendered = render(
      <AuthProvider>
        <MissionControl />
      </AuthProvider>
    );

    expect(await screen.findByRole("heading", { name: heading })).toBeInTheDocument();

    const backLink = screen.getByRole("link", { name: /BACK/i });
    expect(backLink).toHaveAttribute(
      "href",
      "/mission-control?scenario=freeplay&settings=open"
    );

    backLink.addEventListener("click", event => event.preventDefault(), { once: true });
    fireEvent.click(backLink);
    window.history.replaceState(
      null,
      "",
      "/mission-control?scenario=freeplay&settings=open"
    );

    rendered.rerender(
      <AuthProvider>
        <MissionControl />
      </AuthProvider>
    );

    await waitFor(() => {
      expect(screen.getByRole("dialog", { name: "Settings menu" })).toBeInTheDocument();
    });
    expect(window.location.search).toBe("?scenario=freeplay");
  });

  test("Creating a satellite adds it to the database and displays it on the Mission Control screen", async () => {
    mockAssetDatabase.groundStations = [{ id: 1, name: "Houston", latitude: 29.5, longitude: -95.1, altitude: 0 }];
    window.history.replaceState(
      null,
      "",
      "/create-satellite?returnTo=%2Fmission-control%3Fscenario%3DFreeplay"
    );

    const rendered = render(
      <AuthProvider>
        <MissionControl />
      </AuthProvider>
    );

    fireEvent.change(await screen.findByPlaceholderText("Name"), { target: { value: "Test Satellite" } });
    fireEvent.change(screen.getByPlaceholderText("Mass"), { target: { value: "100" } });
    fireEvent.change(screen.getByPlaceholderText("Battery Level (%)"), { target: { value: "100" } });
    await waitFor(() => expect(screen.getByRole("option", { name: "Houston" })).toBeInTheDocument());
    fireEvent.change(screen.getByRole("combobox", { name: "Launch site" }), { target: { value: "Houston" } });
    fireEvent.click(screen.getByRole("button", { name: "Create" }));

    await waitFor(() => expect(mockAssetDatabase.satellites).toHaveLength(1));
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/satellites"),
      expect.objectContaining({ method: "POST" })
    );
    expect(mockAssetDatabase.satellites[0].name).toBe("Test Satellite");

    window.history.replaceState(null, "", "/mission-control?scenario=freeplay");
    rendered.rerender(
      <AuthProvider>
        <MissionControl />
      </AuthProvider>
    );

    expect(await screen.findByText("Test Satellite")).toBeInTheDocument();
  });

  test("Deleting a satellite removes it from the database and displays it on the Mission Control screen", async () => {
    mockAssetDatabase.satellites = [{ id: 1, name: "Satellite to Delete", latitude: 45, longitude: -95, altitude: 560000 }];
    window.history.replaceState(
      null,
      "",
      "/delete-satellite?returnTo=%2Fmission-control%3Fscenario%3DFreeplay"
    );

    const rendered = render(
      <AuthProvider>
        <MissionControl />
      </AuthProvider>
    );

    fireEvent.click(await screen.findByRole("checkbox", { name: /Satellite to Delete/i }));
    fireEvent.click(screen.getByRole("button", { name: "Delete" }));

    await waitFor(() => expect(mockAssetDatabase.satellites).toHaveLength(0));
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/satellites/1"),
      expect.objectContaining({ method: "DELETE" })
    );

    window.history.replaceState(null, "", "/mission-control?scenario=freeplay");
    rendered.rerender(
      <AuthProvider>
        <MissionControl />
      </AuthProvider>
    );

    await waitFor(() => expect(screen.queryByText("Satellite to Delete")).not.toBeInTheDocument());
  });

  test("Creating a ground station adds it to the database and displays it on the Mission Control screen", async () => {
    window.history.replaceState(
      null,
      "",
      "/create-ground-station?returnTo=%2Fmission-control%3Fscenario%3DFreeplay"
    );

    const rendered = render(
      <AuthProvider>
        <MissionControl />
      </AuthProvider>
    );

    fireEvent.change(await screen.findByPlaceholderText("Name"), { target: { value: "Houston Station" } });
    fireEvent.change(screen.getByPlaceholderText("Latitude"), { target: { value: "29.5" } });
    fireEvent.change(screen.getByPlaceholderText("Longitude"), { target: { value: "-95.1" } });
    fireEvent.change(screen.getByPlaceholderText("Altitude"), { target: { value: "0" } });
    fireEvent.click(screen.getByRole("button", { name: "Create" }));

    await waitFor(() => expect(mockAssetDatabase.groundStations).toHaveLength(1));
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/ground-stations"),
      expect.objectContaining({ method: "POST" })
    );
    expect(mockAssetDatabase.groundStations[0].name).toBe("Houston Station");

    window.history.replaceState(null, "", "/mission-control?scenario=freeplay");
    rendered.rerender(
      <AuthProvider>
        <MissionControl />
      </AuthProvider>
    );

    expect(await screen.findByText("Houston Station")).toBeInTheDocument();
  });

  test("Deleting a ground station removes it from the database and the Mission Control screen", async () => {
    mockAssetDatabase.groundStations = [{ id: 1, name: "Station to Delete", latitude: 29.5, longitude: -95.1, altitude: 0 }];
    window.history.replaceState(
      null,
      "",
      "/delete-ground-station?returnTo=%2Fmission-control%3Fscenario%3DFreeplay"
    );

    const rendered = render(
      <AuthProvider>
        <MissionControl />
      </AuthProvider>
    );

    fireEvent.click(await screen.findByRole("checkbox", { name: /Station to Delete/i }));
    fireEvent.click(screen.getByRole("button", { name: "Delete" }));

    await waitFor(() => expect(mockAssetDatabase.groundStations).toHaveLength(0));
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/ground-stations/1"),
      expect.objectContaining({ method: "DELETE" })
    );

    window.history.replaceState(null, "", "/mission-control?scenario=freeplay");
    rendered.rerender(
      <AuthProvider>
        <MissionControl />
      </AuthProvider>
    );

    await waitFor(() => expect(screen.queryByText("Station to Delete")).not.toBeInTheDocument());
  });

  test.each([
    ["name", ""],
    ["mass", "0"],
    ["batteryLevel", "101"],
    ["launchSite", ""],
    ["orbitAltitudeType", "INVALID"],
    ["orbitPathType", "INVALID"]
  ])("Submitting an invalid satellite %s sends a backend error and no database mutation", async (field, invalidValue) => {
    mockAssetDatabase.groundStations = [{ id: 1, name: "Houston", latitude: 29.5, longitude: -95.1, altitude: 0 }];
    window.history.replaceState(null, "", "/create-satellite?returnTo=%2Fmission-control%3Fscenario%3DFreeplay");

    render(
      <AuthProvider>
        <MissionControl />
      </AuthProvider>
    );

    fireEvent.change(await screen.findByPlaceholderText("Name"), { target: { value: "Invalid Satellite" } });
    fireEvent.change(screen.getByPlaceholderText("Mass"), { target: { value: "100" } });
    fireEvent.change(screen.getByPlaceholderText("Battery Level (%)"), { target: { value: "100" } });
    await waitFor(() => expect(screen.getByRole("option", { name: "Houston" })).toBeInTheDocument());
    fireEvent.change(screen.getByRole("combobox", { name: "Launch site" }), { target: { value: "Houston" } });

    const form = screen.getByRole("heading", { name: "Create Satellite" }).closest("main").querySelector("form");
    if (field === "name") {
      fireEvent.change(screen.getByPlaceholderText("Name"), { target: { value: invalidValue } });
    } else if (field === "mass") {
      fireEvent.change(screen.getByPlaceholderText("Mass"), { target: { value: invalidValue } });
    } else if (field === "batteryLevel") {
      fireEvent.change(screen.getByPlaceholderText("Battery Level (%)"), { target: { value: invalidValue } });
    } else if (field === "launchSite") {
      fireEvent.change(form.elements.launchSite, { target: { value: invalidValue } });
    } else if (field === "orbitAltitudeType") {
      const fetchApi = global.fetch.getMockImplementation();
      global.fetch.mockImplementation((url, options) => {
        if (String(url).endsWith("/api/satellites") && options?.method === "POST") {
          return Promise.resolve({
            ok: false,
            status: 400,
            statusText: "Bad Request",
            text: () => Promise.resolve("Invalid satellite orbitAltitudeType")
          });
        }
        return fetchApi(url, options);
      });
    } else {
      const fetchApi = global.fetch.getMockImplementation();
      global.fetch.mockImplementation((url, options) => {
        if (String(url).endsWith("/api/satellites") && options?.method === "POST") {
          return Promise.resolve({
            ok: false,
            status: 400,
            statusText: "Bad Request",
            text: () => Promise.resolve("Invalid satellite orbitPathType")
          });
        }
        return fetchApi(url, options);
      });
    }

    fireEvent.submit(form);

    await waitFor(() => expect(window.alert).toHaveBeenCalled());
    expect(window.alert).toHaveBeenCalledWith(expect.stringContaining(`Invalid satellite ${field}`));
    expect(mockAssetDatabase.satellites).toHaveLength(0);
  });

  test.each([
    ["semiMajorAxis", "6378137"],
    ["eccentricity", "1"],
    ["inclination", "181"],
    ["argumentOfPerigee", "360"],
    ["raan", "360"],
    ["meanAnomaly", "360"]
  ])("Submitting an invalid satellite custom orbit %s sends a backend error", async (field, invalidValue) => {
    mockAssetDatabase.groundStations = [{ id: 1, name: "Houston", latitude: 29.5, longitude: -95.1, altitude: 0 }];
    window.history.replaceState(null, "", "/create-satellite?returnTo=%2Fmission-control%3Fscenario%3DFreeplay");

    render(
      <AuthProvider>
        <MissionControl />
      </AuthProvider>
    );

    fireEvent.change(await screen.findByPlaceholderText("Name"), { target: { value: "Invalid Orbit Satellite" } });
    fireEvent.change(screen.getByPlaceholderText("Mass"), { target: { value: "100" } });
    fireEvent.change(screen.getByPlaceholderText("Battery Level (%)"), { target: { value: "100" } });
    await waitFor(() => expect(screen.getByRole("option", { name: "Houston" })).toBeInTheDocument());
    fireEvent.change(screen.getByRole("combobox", { name: "Launch site" }), { target: { value: "Houston" } });

    const form = screen.getByRole("heading", { name: "Create Satellite" }).closest("main").querySelector("form");
    fireEvent.change(form.elements.orbitAltitudeType, { target: { value: "CUSTOM" } });
    fireEvent.change(form.elements.orbitPathType, { target: { value: "CUSTOM" } });

    fireEvent.change(form.elements.semiMajorAxis, { target: { value: "7000000" } });
    fireEvent.change(form.elements.eccentricity, { target: { value: "0.1" } });
    fireEvent.change(form.elements.inclination, { target: { value: "45" } });
    fireEvent.change(form.elements.argumentOfPerigee, { target: { value: "90" } });
    fireEvent.change(form.elements.raan, { target: { value: "45" } });
    fireEvent.change(form.elements.meanAnomaly, { target: { value: "180" } });
    fireEvent.change(form.elements[field], { target: { value: invalidValue } });

    fireEvent.submit(form);

    await waitFor(() => expect(window.alert).toHaveBeenCalled());
    expect(window.alert).toHaveBeenCalledWith(expect.stringContaining(`Invalid satellite ${field}`));
    expect(mockAssetDatabase.satellites).toHaveLength(0);
  });

  test.each([
    ["name", ""],
    ["latitude", "91"],
    ["longitude", "181"],
    ["altitude", "-1"]
  ])("Submitting an invalid ground station %s sends a backend error and no database mutation", async (field, invalidValue) => {
    window.history.replaceState(null, "", "/create-ground-station?returnTo=%2Fmission-control%3Fscenario%3DFreeplay");

    render(
      <AuthProvider>
        <MissionControl />
      </AuthProvider>
    );

    fireEvent.change(await screen.findByPlaceholderText("Name"), { target: { value: "Invalid Station" } });
    fireEvent.change(screen.getByPlaceholderText("Latitude"), { target: { value: "29.5" } });
    fireEvent.change(screen.getByPlaceholderText("Longitude"), { target: { value: "-95.1" } });
    fireEvent.change(screen.getByPlaceholderText("Altitude"), { target: { value: "0" } });

    const placeholder = {
      name: "Name",
      latitude: "Latitude",
      longitude: "Longitude",
      altitude: "Altitude"
    }[field];
    fireEvent.change(screen.getByPlaceholderText(placeholder), { target: { value: invalidValue } });

    const form = screen.getByRole("heading", { name: "Create Ground Station" }).closest("main").querySelector("form");
    fireEvent.submit(form);

    await waitFor(() => expect(window.alert).toHaveBeenCalled());
    expect(window.alert).toHaveBeenCalledWith(expect.stringContaining(`Invalid ground station ${field}`));
    expect(mockAssetDatabase.groundStations).toHaveLength(0);
  });
});
