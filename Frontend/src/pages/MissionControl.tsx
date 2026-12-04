import { useRef, useState, useEffect, useMemo } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { createPortal } from "react-dom";
import { MdLocationPin } from "react-icons/md";
import { FaChevronDown, FaChevronUp, FaPlus, FaSatellite } from "react-icons/fa";
import { API_URL, WS_URL, authFetch, getAuthToken } from "../config/api";

import CreateSatellite from "./CreateSatellite";
import DeleteSatellite from "./DeleteSatellite";
import CreateGroundStation from "./CreateGroundStation";
import DeleteGroundStation from "./DeleteGroundStation";

import PauseButton from "../components/PauseButton";
import GlobeNavigation from "../components/GlobeNavigation";
import { formatNumber } from "../utils/format";
import ScenarioPanel, { type MissionRun, type Scenario } from "../components/ScenarioPanel";
import { getSimulationReturnPath } from "../utils/navigation";
import { GUEST_DEBRIEF_KEY, useAuth } from "../context/AuthContext";

import { Viewer, Entity, BillboardGraphics, EllipseGraphics, ModelGraphics } from "resium";
import Graticule from "cesium-graticule";
import { buildModuleUrl, Cartesian3, Color, Ellipsoid, EasingFunction, HeadingPitchRange, ImageryLayer, Material, Matrix4, PolylineCollection, SceneTransforms, ScreenSpaceEventType, TileMapServiceImageryProvider, Transforms, Math as CesiumMath } from "cesium";
import "cesium/Build/Cesium/Widgets/widgets.css";


// Distance the camera sits from a tracked satellite (meters)
const SATELLITE_VIEW_RANGE = 14_000_000;

// Preferred tilt away from straight-down (nadir), in degrees. This gives a slightly
// angled view instead of a perfectly top-down one, but it is automatically reduced
// for high orbits so the Earth always stays behind the satellite.
const PREFERRED_OFF_NADIR_DEG = 35;

// Fraction of the Earth's apparent angular radius (as seen from the satellite) that the
// view direction is allowed to use. <1 keeps the Earth well behind the satellite rather
// than just barely grazing its edge.
const EARTH_BACKDROP_MARGIN = 0.6;
const EMPTY_ORBIT_PATH: Cartesian3[] = [];
const ORBIT_PATH_COLOR = Color.CYAN.withAlpha(0.35);
const SELECTED_ORBIT_PATH_COLOR = Color.CYAN.withAlpha(0.8);
const TARGET_ZONE_COLOR = Color.ORANGE.withAlpha(0.25);
const SOLAR_ZONE_COLOR = Color.YELLOW.withAlpha(0.2);
// How each zone objective type is drawn on the globe
const ZONE_STYLES: Record<string, { name: string; fill: Color; outline: Color }> = {
  DEPLOY_PAYLOAD: { name: "Payload Target", fill: TARGET_ZONE_COLOR, outline: Color.ORANGE },
  TOGGLE_SOLAR_PANELS: { name: "Solar Panel Checkpoint", fill: SOLAR_ZONE_COLOR, outline: Color.YELLOW },
};
const MISSION_POLL_INTERVAL_MS = 2000;

/**
 * Computes how far the camera may tilt away from nadir (straight down at Earth's center)
 * while still guaranteeing that the Earth is directly behind the satellite in the view.
 *
 * The camera looks from outside the satellite, through the satellite, and onward. From the
 * satellite's point of view, the Earth is a disc of angular radius asin(R / r) centered on
 * nadir. The line of sight continues into that disc only if the angle between the viewing
 * direction and nadir is smaller than asin(R / r).
 *   - LEO (~7,000 km radius): Earth disc is ~70° wide, so large tilts are fine.
 *   - GEO (~42,164 km radius): Earth disc is only ~8.7° wide, so the tilt must be tiny.
 */
function getOffNadirAngle(satellitePosition: Cartesian3): number {
  const earthRadius = Ellipsoid.WGS84.minimumRadius; // conservative (polar) radius
  const satelliteRadius = Cartesian3.magnitude(satellitePosition);

  // If the satellite is at/below the surface, just look straight down.
  if (satelliteRadius <= earthRadius) return 0;

  const earthAngularRadius = Math.asin(earthRadius / satelliteRadius);
  const maxAngle = earthAngularRadius * EARTH_BACKDROP_MARGIN;
  const preferredAngle = CesiumMath.toRadians(PREFERRED_OFF_NADIR_DEG);

  // Never use exactly 0 (looking exactly along the frame's Z axis makes the camera's
  // right/up vectors degenerate).
  const minAngle = CesiumMath.toRadians(2);

  return Math.max(minAngle, Math.min(preferredAngle, maxAngle));
}

function Main() {
  const apiUrl = API_URL;
  const wsUrl = WS_URL;
  const { activeSessionId, setActiveSession, logout, isGuest, authFetch: authenticatedFetch } = useAuth();

  const [simulationSpeed, setSimulationSpeed] = useState<number | null>(null);
  const [speedPending, setSpeedPending] = useState(false);
  const [speedError, setSpeedError] = useState("");
  const speedRequestPending = useRef(false);
  const debriefNavigated = useRef(false);
  const [openingDebrief, setOpeningDebrief] = useState(false);
  const [missionResultDismissed, setMissionResultDismissed] = useState(false);

  const [isPaused, setIsPaused] = useState(false);
  const [pauseLoading, setPauseLoading] = useState(false);
  const [isChangingMode, setIsChangingMode] = useState(false);
  const [sessionActionError, setSessionActionError] = useState("");
  const [menuOpen, setMenuOpen] = useState(() => new URLSearchParams(window.location.search).get("settings") === "open");
  const [endSessionAction, setEndSessionAction] = useState<"Going back" | "Changing mode" | "Leaving guest mode" | null>(null);
  const [showLatLongLines, setShowLatLongLines] = useState(true);
  const [showOrbitLines, setShowOrbitLines] = useState(true);
  const [cesiumViewer, setCesiumViewer] = useState<any>(null);
  const [selectedFeature, setSelectedFeature] = useState<any>(null);
  const graticuleRef = useRef<Graticule | null>(null);

  const [satelliteData, setSatelliteData] = useState<any[]>([]);
  const [selectedSatelliteId, setSelectedSatelliteId] = useState<any>(null);
  const orbitPathCache = useRef(new Map<number, Cartesian3[]>());
  const orbitLines = useRef(new Map<number, any>());
  const orbitLineCollection = useRef<PolylineCollection | null>(null);

  const [groundStationData, setGroundStationData] = useState<any[]>([]);
  const [selectedGroundStationId, setSelectedGroundStationId] = useState<any>(null);

  const [contactStatus, setContactStatus] = useState<{
    simulationTime?: string;
    currentlyVisible: boolean;
    nextLos: string | null;
    nextAos: string | null;
  } | null>(null);
  const contactReceivedAt = useRef(Date.now());
  const [timeLeft, setTimeLeft] = useState('');
  const [isFetching, setIsFetching] = useState(false);

  const [solarPanelsDeployed, setSolarPanelsDeployed] = useState(false);
  const [payloadDeployed, setPayloadDeployed] = useState(true);

  // "Scenario #N" is the Nth pre-made scenario ordered by ID; free play has no number
  const scenarioParam = new URLSearchParams(window.location.search).get("scenario");
  const initialScenarioNumber = scenarioParam === null && localStorage.getItem("astra_mode") === "SCENARIO"
    ? 1
    : Number(scenarioParam);
  const isScenario = Number.isInteger(initialScenarioNumber) && initialScenarioNumber >= 1;
  const [scenarios, setScenarios] = useState<Scenario[]>([]);
  const [scenario, setScenario] = useState<Scenario | null>(null);
  const [scenarioError, setScenarioError] = useState("");
  const [launching, setLaunching] = useState(false);
  const [missionSatelliteId, setMissionSatelliteId] = useState<number | null>(null);
  const [mission, setMission] = useState<MissionRun | null>(null);
  // Which side panel is open as a bottom sheet on small screens (both are always shown on wide screens)
  const [mobilePanel, setMobilePanel] = useState<"telemetry" | "mission" | null>(isScenario ? "mission" : null);
  const toggleMobilePanel = (panel: "telemetry" | "mission") => setMobilePanel(current => current === panel ? null : panel);
  const mobileSheetOpen = mobilePanel === "telemetry" || (mobilePanel === "mission" && scenario != null);
  const pendingSatelliteSelection = useRef<number | null>(null);

  const visibleSatellites = satelliteData;
  const visibleGroundStations = groundStationData;

  const popupRef = useRef<HTMLDivElement | null>(null);

  // Bundled map, as the default Cesium Ion imagery needs a valid token and the globe won't draw without it
  const baseLayer = useMemo(() => ImageryLayer.fromProviderAsync(
    TileMapServiceImageryProvider.fromUrl(buildModuleUrl("Assets/Textures/NaturalEarthII"))
  ), []);

  const JSCPin = `data:image/svg+xml,${encodeURIComponent(renderToStaticMarkup(<MdLocationPin color="#00c950" />))}`;

  const changeMode = async () => {
    setIsChangingMode(true);
    setSessionActionError("");

    try {
      const response = await authenticatedFetch(`${apiUrl}/api/simulation/sessions/end`, { method: "POST" });
      if (!response.ok) {
        const details = (await response.text()).trim();
        throw new Error(details || `Unable to end simulation session (${response.status})`);
      }

      setActiveSession(null, null);
      window.history.replaceState(null, "", "/mode-selection");
    } catch (error) {
      setSessionActionError(error instanceof Error ? error.message : "Unable to change simulation mode.");
    } finally {
      setIsChangingMode(false);
    }
  };

  const handleLogout = () => {
    logout();
    window.history.replaceState(null, "", "/login");
  };

  useEffect(() => {
    const url = new URL(window.location.href);
    if (url.searchParams.has("settings")) {
      url.searchParams.delete("settings");
      window.history.replaceState(null, "", url);
    }
  }, []);

  useEffect(() => {
    if (!cesiumViewer) return;

    const graticule = new Graticule(cesiumViewer, {
      color: Color.GRAY.withAlpha(0.55),
      meridians: false,
      labelOptions: {
        fillColor: Color.GRAY,
        outlineColor: Color.BLACK
      }
    });
    graticuleRef.current = graticule;

    return () => {
      if (graticuleRef.current === graticule) graticuleRef.current = null;
      if (!graticule.isDestroyed) graticule.destory();
    };
  }, [cesiumViewer]);

  useEffect(() => {
    if (graticuleRef.current) graticuleRef.current.visible = showLatLongLines;
  }, [cesiumViewer, showLatLongLines]);

  useEffect(() => {
    if (!cesiumViewer) return;

    const collection = cesiumViewer.scene.primitives.add(new PolylineCollection());
    collection.show = showOrbitLines;
    orbitLineCollection.current = collection;
    orbitLines.current.clear();

    return () => {
      if (orbitLineCollection.current === collection) {
        orbitLineCollection.current = null;
        orbitLines.current.clear();
      }
      if (!cesiumViewer.isDestroyed()) {
        cesiumViewer.scene.primitives.remove(collection);
      }
    };
  }, [cesiumViewer]);

  useEffect(() => {
    if (orbitLineCollection.current) orbitLineCollection.current.show = showOrbitLines;
  }, [cesiumViewer, showOrbitLines]);

  useEffect(() => {
    const collection = orbitLineCollection.current;
    if (!collection) return;

    const satellitesWithPaths = new Set<number>();

    visibleSatellites.forEach(satellite => {
      if (!satellite.orbitPath || satellite.orbitPath.length < 2) return;

      const satelliteId = satellite.id as number;
      satellitesWithPaths.add(satelliteId);
      let line = orbitLines.current.get(satelliteId);

      if (!line) {
        line = collection.add({
          positions: satellite.orbitPath,
          width: satelliteId === selectedSatelliteId ? 2.5 : 1.5,
          material: Material.fromType(Material.ColorType, {
            color: satelliteId === selectedSatelliteId ? SELECTED_ORBIT_PATH_COLOR : ORBIT_PATH_COLOR
          }),
          id: `orbit-${satelliteId}`
        });
        orbitLines.current.set(satelliteId, line);
      } else {
        line.positions = satellite.orbitPath;
        const selected = satelliteId === selectedSatelliteId;
        const width = selected ? 2.5 : 1.5;
        if (line.width !== width) {
          line.width = width;
          line.material.uniforms.color = selected ? SELECTED_ORBIT_PATH_COLOR : ORBIT_PATH_COLOR;
        }
      }
    });

    orbitLines.current.forEach((line, satelliteId) => {
      if (!satellitesWithPaths.has(satelliteId)) {
        collection.remove(line);
        orbitLines.current.delete(satelliteId);
      }
    });
  }, [visibleSatellites, selectedSatelliteId, cesiumViewer]);

  // Get fresh data whenever the satellite is switched
  function handleSwitchSatellite(id: number) {
    setSelectedSatelliteId(id);

    const selectedSat = satelliteData.find(sat => sat.id === id);

    if (selectedSat) {
      setPayloadDeployed(selectedSat.payloadDeployed);
      setSolarPanelsDeployed(selectedSat.solarPanelsDeployed);
    }
  }

  // Get fresh data whenever the ground station is switched
  function handleSwitchGroundStation(id: number) {
    setSelectedGroundStationId(id);
  }

  // Connect to WebSocket for live satellite telemetry
  useEffect(() => {
    const url = new URL(wsUrl);
    const token = getAuthToken();
    if (token) url.searchParams.set("token", token);
    const sessionId = localStorage.getItem("astra_session_id");
    if (sessionId) url.searchParams.set("sessionId", sessionId);
    const ws = new WebSocket(url.toString());

    ws.onopen = () => {
      console.log("Connected to telemetry WebSocket");
    };

    ws.onmessage = (event) => {
      try {
        const parsedData = JSON.parse(event.data);

        // Check for the specific orbital.telemetry payload structure
        if (parsedData.type === "orbital.telemetry" && Array.isArray(parsedData.satellites)) {

          if (!speedRequestPending.current && [1, 2, 10].includes(parsedData.speedMultiplier)) {
            setSimulationSpeed(parsedData.speedMultiplier);
          }

          // Sort by ID to ensure the button list order never changes
          const data = parsedData.satellites
            .sort((a: any, b: any) => a.id - b.id)
            .map((satellite: any) => {
              let orbitPath = orbitPathCache.current.get(satellite.id);
              const receivedOrbitPath = Array.isArray(satellite.orbitPath)
                ? satellite.orbitPath.map((point: { x: number; y: number; z: number }) =>
                  new Cartesian3(point.x, point.y, point.z)
                )
                : undefined;

              if (receivedOrbitPath && receivedOrbitPath.length > 1) {
                orbitPath = receivedOrbitPath;
                orbitPathCache.current.set(satellite.id, receivedOrbitPath);
              }

              return { ...satellite, orbitPath: orbitPath ?? EMPTY_ORBIT_PATH };
            });

          setSatelliteData(data);

          // Initialize defaults only if a satellite hasn't been selected yet
          setSelectedSatelliteId((prevId: any) => {
            if (!prevId && !isScenario && data.length > 0) {
              setSolarPanelsDeployed(data[0].solarPanelsDeployed);
              setPayloadDeployed(data[0].payloadDeployed);
              return data[0].id;
            }
            return prevId;
          });
        } else {
          console.warn("Unexpected WebSocket payload format:", parsedData);
        }
      } catch (error) {
        console.error("Error parsing telemetry WebSocket data:", error);
      }
    };

    ws.onerror = (error) => {
      console.error("WebSocket error:", error);
    };

    ws.onclose = () => {
      console.log("Disconnected from telemetry WebSocket");
    };

    return () => {
      ws.close();
    };
  }, [wsUrl]);

  // Get ground station data from the API
  useEffect(() => {
    authFetch(apiUrl + "/api/ground-stations")
      .then((response) => {
        if (!response.ok) throw new Error("Unable to load ground stations");
        return response.json();
      })
      .then((data) => {
        const groundStations = Array.isArray(data) ? data : [];
        setGroundStationData(groundStations);

        if (!isScenario && groundStations.length > 0) {
          setSelectedGroundStationId(groundStations[0].id);
        }

        console.log(groundStations);
      })
      .catch((error) => {
        console.error("Error fetching ground station data:", error);
      });
  }, [apiUrl]);

  // Load the pre-made scenarios and select the one named in the URL (Scenario #1 by default)
  useEffect(() => {
    if (!isScenario) return;

    authFetch(apiUrl + "/api/scenarios")
      .then(response => {
        if (!response.ok) throw new Error("Unable to load scenarios");
        return response.json();
      })
      .then((data: Scenario[]) => {
        const sorted = [...data].sort((a, b) => a.id - b.id);
        setScenarios(sorted);
        const selected = sorted[initialScenarioNumber - 1];
        if (selected) {
          setScenario(selected);
          setSelectedGroundStationId(selected.launchSite?.id ?? null);
        } else {
          setScenarioError(`Scenario #${initialScenarioNumber} does not exist`);
        }
      })
      .catch(error => setScenarioError(error.message));
  }, [apiUrl, isScenario, initialScenarioNumber]);

  // Switch to another pre-made scenario before launch and keep the URL in sync
  const selectScenario = (scenarioId: number) => {
    const index = scenarios.findIndex(candidate => candidate.id === scenarioId);
    if (index < 0 || mission) return;

    const selected = scenarios[index];
    setScenario(selected);
    setScenarioError("");
    setSelectedGroundStationId(selected.launchSite?.id ?? null);

    const url = new URL(window.location.href);
    url.searchParams.set("scenario", String(index + 1));
    window.history.replaceState(window.history.state, "", `${url.pathname}${url.search}${url.hash}`);
  };

  const fetchMission = async (satelliteId: number) => {
    try {
      const response = await authFetch(apiUrl + `/api/satellites/${satelliteId}/mission`);
      if (response.ok) setMission(await response.json());
    } catch (error) {
      console.error("Failed to fetch mission progress", error);
    }
  };

  // Poll mission progress until the mission is completed or failed
  const missionFinished = mission != null && mission.status !== "IN_PROGRESS";
  useEffect(() => {
    if (missionSatelliteId == null || missionFinished) return;

    const timer = setInterval(() => fetchMission(missionSatelliteId), MISSION_POLL_INTERVAL_MS);
    return () => clearInterval(timer);
  }, [apiUrl, missionSatelliteId, missionFinished]);

  // The simulation keeps running after the mission ends; the session only ends when the user opens the debrief
  const openDebrief = async () => {
    if (debriefNavigated.current) return;
    debriefNavigated.current = true;
    setOpeningDebrief(true);
    try {
      const response = await authenticatedFetch(`${apiUrl}/api/simulation/sessions/end`, { method: "POST" });
      // A guest's session is deleted when it ends, so the server hands back the debrief right away
      if (isGuest && response.status === 200) {
        sessionStorage.setItem(GUEST_DEBRIEF_KEY, JSON.stringify(await response.json()));
      }
    } catch (error) {
      console.error("Failed to end simulation session", error);
    }
    const sessionId = activeSessionId || localStorage.getItem("astra_session_id");
    setActiveSession(null, null);
    const target = isGuest ? "/debrief?guest=1" : sessionId ? `/debrief?sessionId=${encodeURIComponent(sessionId)}` : "/debrief";
    window.location.assign(target);
  };

  // Select the scenario satellite once its first telemetry arrives and its entity exists
  useEffect(() => {
    const satelliteId = pendingSatelliteSelection.current;
    if (satelliteId != null && satelliteData.some(satellite => satellite.id === satelliteId)) {
      pendingSatelliteSelection.current = null;
      handleSwitchSatellite(satelliteId);
    }
  }, [satelliteData]);

  const launchScenarioSatellite = async () => {
    if (!scenario?.launchSite) return;

    setLaunching(true);
    setScenarioError("");

    try {
      // The briefing calls for a LEO EQUATORIAL orbit, which the backend raises to the launch site latitude so the
      // satellite heads due east from the launch site after climbing to orbit
      const response = await authFetch(apiUrl + "/api/satellites", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          name: `${scenario.name} Satellite`,
          mass: 500,
          batteryLevel: 100,
          orbitAltitudeType: "LEO",
          orbitPathType: "EQUATORIAL",
          launchSite: scenario.launchSite.name,
          scenarioId: scenario.id
        })
      });

      if (!response.ok) {
        const details = (await response.text()).trim();
        throw new Error(`Launch failed (${response.status}): ${details || response.statusText}`);
      }

      const satellite = await response.json();
      pendingSatelliteSelection.current = satellite.id;
      setMissionSatelliteId(satellite.id);
      setSelectedGroundStationId(scenario.launchSite.id);
      await fetchMission(satellite.id);
    } catch (error) {
      setScenarioError(error instanceof Error ? error.message : "Launch failed");
    } finally {
      setLaunching(false);
    }
  };

  // Calculate the countdown timer for the next LOS or AOS based on the current contact status
  useEffect(() => {
    if (!contactStatus || isPaused) return;

    // Check if we are counting down to the next LOS or AOS
    const targetTimeStr = contactStatus.currentlyVisible ? contactStatus.nextLos : contactStatus.nextAos;

    if (!targetTimeStr) {
      setTimeLeft("No upcoming passes scheduled");
      return;
    }

    const targetTime = new Date(targetTimeStr).getTime();

    const calculateTimeLeft = () => {
      const now = contactStatus.simulationTime
        ? new Date(contactStatus.simulationTime).getTime() + (Date.now() - contactReceivedAt.current) * (simulationSpeed ?? 1)
        : Date.now();
      const difference = targetTime - now;

      if (difference <= 0) {
        // When time is up, fetch the new status from the backend.
        fetchStatus();
        return "00:00:00";
      }

      // Math to format HH:MM:SS
      const hours = Math.floor(difference / (1000 * 60 * 60)).toString().padStart(2, '0');
      const minutes = Math.floor((difference % (1000 * 60 * 60)) / (1000 * 60)).toString().padStart(2, '0');
      const seconds = Math.floor((difference % (1000 * 60)) / 1000).toString().padStart(2, '0');

      return `${hours}:${minutes}:${seconds}`;
    };

    // Run the calculation immediately, then every 1 second
    setTimeLeft(calculateTimeLeft());
    const timer = setInterval(() => {
      setTimeLeft(calculateTimeLeft());
    }, 1000);

    // Clear the timer when component unmounts or status changes
    return () => clearInterval(timer);
  }, [contactStatus, simulationSpeed,isPaused]);

  // Effect to handle selected entity changes, camera tracking, and the popup position
  useEffect(() => {
    if (!cesiumViewer) return;

    const camera = cesiumViewer.camera;

    // Double-clicking an entity makes Cesium set viewer.trackedEntity, which would fight with
    // the custom satellite tracking below. We handle all tracking ourselves, so disable it.
    cesiumViewer.screenSpaceEventHandler.removeInputAction(ScreenSpaceEventType.LEFT_DOUBLE_CLICK);

    // The satellite the camera is currently locked onto (null while flying or when nothing is tracked)
    let trackedSatellite: any = null;
    const enuScratch = new Matrix4();
    const positionScratch = new Cartesian3();

    // Release any camera lock, keeping the camera exactly where it is in world space
    const releaseCamera = () => {
      trackedSatellite = null;
      camera.lookAtTransform(Matrix4.IDENTITY);
    };

    const onSelectedEntityChanged = (entity: any) => {
      // Always drop any previous lock first so flyTo can move the camera freely
      cesiumViewer.trackedEntity = undefined;
      releaseCamera();

      if (entity && entity.position) {
        const isSatellite = typeof entity.id === "string" && entity.id.startsWith("satellite-");
        setSelectedFeature({
          name: entity.name,
          description: entity.description ? entity.description.getValue(cesiumViewer.clock.currentTime) : ""
        });

        // --- Camera setup ---
        // For satellites we work in the satellite's local East-North-Up (ENU) frame, where Up
        // is radially away from Earth's center. The camera sits "above" the satellite
        // (radially outward) and is tilted by a small off-nadir angle toward the north. The
        // view ray then passes through the satellite and continues into the Earth's disc, so
        // Earth is always the backdrop. The tilt is limited based on the satellite's orbit
        // radius (see getOffNadirAngle), which makes this work for high orbits too.
        let targetPitch = CesiumMath.toRadians(-45);
        let targetRange = 900_000;
        let offNadir = 0;

        if (isSatellite) {
          const satellitePosition = entity.position.getValue(cesiumViewer.clock.currentTime);
          offNadir = satellitePosition ? getOffNadirAngle(satellitePosition) : CesiumMath.toRadians(PREFERRED_OFF_NADIR_DEG);

          // Pitch is measured from the horizon: -90° = straight down at Earth's center.
          targetPitch = -(CesiumMath.PI_OVER_TWO - offNadir);
          targetRange = SATELLITE_VIEW_RANGE;
        }

        const flight = cesiumViewer.flyTo(entity, {
          duration: 3,
          easingFunction: EasingFunction.QUADRATIC_IN,
          offset: new HeadingPitchRange(0, targetPitch, targetRange)
        });

        if (isSatellite) {
          void flight.then((completed: boolean) => {
            // Bail if the flight was cancelled or the user selected something else meanwhile
            if (!completed || cesiumViewer.selectedEntity !== entity) return;

            const position = entity.position.getValue(cesiumViewer.clock.currentTime, positionScratch);
            if (!position) return;

            // Camera offset FROM the satellite in its local ENU frame:
            //   East  (x): 0                         -> heading 0 (looking North)
            //   North (y): -range * sin(offNadir)    -> camera sits slightly south of the satellite
            //   Up    (z):  range * cos(offNadir)    -> camera sits above the satellite
            // This is the same pose the flight just ended at, so there is no visible jump.
            const offset = new Cartesian3(
              0,
              -targetRange * Math.sin(offNadir),
              targetRange * Math.cos(offNadir)
            );

            Transforms.eastNorthUpToFixedFrame(position, Ellipsoid.WGS84, enuScratch);
            camera.lookAtTransform(enuScratch, offset);
            trackedSatellite = entity;
          });
        }
      } else {
        setSelectedFeature(null);
      }
    };

    cesiumViewer.selectedEntityChanged.addEventListener(onSelectedEntityChanged);

    const onPreRender = () => {
      // --- Camera tracking ---
      // Cesium's built-in trackedEntity/viewFrom re-derives its reference frame from the
      // entity's velocity, which changes as the satellite moves (and as its position is
      // replaced by each telemetry update). That made the camera swing off to the side and
      // lose the Earth, especially for high orbits. Instead we always use the satellite's
      // ENU frame, whose "Up" axis is radial, so the Earth stays directly behind the
      // satellite no matter how it moves.
      //
      // camera.position is expressed in the camera's current reference frame (the ENU frame
      // from the previous frame), so reading it gives us the local offset, including any
      // orbiting/zooming the user has done. We then re-anchor that same offset to the
      // satellite's new position.
      if (trackedSatellite && trackedSatellite.position) {
        const position = trackedSatellite.position.getValue(cesiumViewer.clock.currentTime, positionScratch);

        if (position) {
          const localOffset = Cartesian3.clone(camera.position);
          Transforms.eastNorthUpToFixedFrame(position, Ellipsoid.WGS84, enuScratch);
          camera.lookAtTransform(enuScratch, localOffset);
        }
      }

      // --- Popup positioning ---
      if (cesiumViewer.selectedEntity && popupRef.current) {
        const position = cesiumViewer.selectedEntity.position.getValue(cesiumViewer.clock.currentTime);

        if (position) {
          const canvasPosition = SceneTransforms.worldToWindowCoordinates(cesiumViewer.scene, position);

          if (canvasPosition) {
            popupRef.current.style.display = 'block';
            popupRef.current.style.left = `${canvasPosition.x}px`;
            popupRef.current.style.top = `${canvasPosition.y - 20}px`;
          } else {
            popupRef.current.style.display = 'none';
          }
        }
      }
    };

    cesiumViewer.scene.preRender.addEventListener(onPreRender);

    return () => {
      cesiumViewer.selectedEntityChanged.removeEventListener(onSelectedEntityChanged);
      cesiumViewer.scene.preRender.removeEventListener(onPreRender);

      if (!cesiumViewer.isDestroyed()) {
        releaseCamera();
      }
    };
  }, [cesiumViewer]);

  useEffect(() => {
    authFetch(apiUrl + "/api/simulation/pause")
    .then(response => response.ok ? response.json() : null)
    .then(data => {
      if (data && typeof data.paused === "boolean") {
        setIsPaused(data.paused);
      }
    })
    .catch(error => console.error("Failed to fetch pause state: ", error));
  }, [apiUrl]);

  const togglePause = async (nextPaused: boolean) => {
    setPauseLoading(true);
    try {
      const response = await authFetch(apiUrl + "/api/simulation/pause", {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({paused: nextPaused})
      });

      if (!response.ok) throw new Error("Unable to update simulation pause state");

      const data = await response.json();

      setIsPaused(data.paused);

      if (!data.paused && selectedSatelliteId && selectedGroundStationId) {
        fetchStatus();
      }
    } catch (error) {
      console.error("Error pausing simulation: ", error);
    } finally {
      setPauseLoading(false);
    }
  }

  useEffect(() => {
    let active = true;

    authFetch(apiUrl + "/api/simulation/speed")
      .then(response => {
        if (!response.ok) throw new Error("Unable to load simulation speed");
        return response.json();
      })
      .then(data => { if (active) setSimulationSpeed(data.speedMultiplier); })
      .catch(error => { if (active) setSpeedError(error.message); });

    return () => { active = false; };
  }, [apiUrl]);

  const changeSimulationSpeed = async (multiplier: number) => {
    speedRequestPending.current = true;
    setSpeedPending(true);
    setSpeedError("");

    try {
      const response = await authFetch(apiUrl + "/api/simulation/speed", {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ speedMultiplier: multiplier })
      });

      if (!response.ok) throw new Error("Unable to change simulation speed");

      const data = await response.json();
      setSimulationSpeed(data.speedMultiplier);
    }
    catch (error) {
      setSpeedError(error instanceof Error ? error.message : "Unable to change simulation speed");
    }
    finally {
      speedRequestPending.current = false;
      setSpeedPending(false);
    }
  };

  // Select the satellite entity in Cesium whenever the selected satellite changes
  // (selecting it triggers the camera flight + tracking in the effect above)
  useEffect(() => {
    if (!cesiumViewer) return;

    if (selectedSatelliteId == null) return;

    const satelliteEntity = cesiumViewer.entities.getById(`satellite-${selectedSatelliteId}`);
    if (!satelliteEntity) return;

    if (cesiumViewer.selectedEntity !== satelliteEntity) {
      cesiumViewer.selectedEntity = satelliteEntity;
    }

  }, [cesiumViewer, selectedSatelliteId]);

  // Fetch initial status once both IDs are loaded, and refetch if they change
  useEffect(() => {
    if (selectedSatelliteId && selectedGroundStationId) {
      fetchStatus();
    }
  }, [selectedSatelliteId, selectedGroundStationId, simulationSpeed]);

  // Fetch the contact status
  const fetchStatus = async () => {
    console.log("Fetching contact status...");
    setIsFetching(true);
    try {
      const response = await authFetch(apiUrl + `/api/contacts/status?satelliteId=${selectedSatelliteId}&groundStationId=${selectedGroundStationId}`);
      if (response.ok) {
        const data = await response.json();
        console.log("Fetched contact status:", data);
        contactReceivedAt.current = Date.now();
        setContactStatus(data);
      }
    } catch (error) {
      console.error("Failed to fetch contact status", error);
    }
    setIsFetching(false);
  };

  const toggleSolarPanels = async () => {
    console.log("Toggling solar panels...");

    const response = await authFetch(apiUrl + `/api/satellites/${selectedSatelliteId}/commands/toggle-solar-panels?groundStationId=${selectedGroundStationId}`, {
      method: "PUT",
      headers: {
        'content-type': 'application/json'
      }
    });

    if (!response.ok) {
      const details = await response.text();
      alert(details);
      console.error("Failed to toggle solar panels:", response.statusText, details);
    } else {
      const data = await response.json();
      const panelsDeployed = Boolean(data.solarPanelsDeployed);
      if (!panelsDeployed) {
        console.log("Solar panels retracted successfully.", data);
      } else {
        console.log("Solar panels deployed successfully.", data);
      }
      setSolarPanelsDeployed(panelsDeployed);
      setSatelliteData((current) => current.map((satellite) =>
        satellite.id === data.id ? { ...satellite, solarPanelsDeployed: panelsDeployed } : satellite
      ));
    }
  };

  const divertPower = async () => {
    if (!selectedSatelliteId || !selectedGroundStationId) return;

    try {
      const response = await authFetch(apiUrl + `/api/satellites/${selectedSatelliteId}/commands/divert-power?groundStationId=${selectedGroundStationId}`, {
        method: "PUT",
        headers: { "content-type": "application/json" }
      });

      if (!response.ok) {
        const details = (await response.text()).trim();
        throw new Error(details || `Failed to divert power (${response.status})`);
      }

      const data = await response.json();
      setSatelliteData((current) => current.map((satellite) =>
        satellite.id === data.id ? { ...satellite, ...data } : satellite
      ));
    } catch (error) {
      window.alert(error instanceof Error ? error.message : "Failed to divert power.");
    }
  };

  const releasePayload = async () => {
    if (payloadDeployed) {
      window.alert("Payload has already been released.");
      return;
    }
    console.log("Releasing payload...");

    const response = await authFetch(apiUrl + `/api/satellites/${selectedSatelliteId}/commands/deploy-payload?groundStationId=${selectedGroundStationId}`, {
      method: "PUT",
      headers: {
        'content-type': 'application/json'
      }
    });

    if (!response.ok) {
      const details = await response.text();
      alert(details);
      console.error("Failed to release payload:", response.statusText, details);
    } else {
      const data = await response.json();
      console.log("Payload released successfully.", data);
      const isPayloadDeployed = Boolean(data.payloadDeployed);
      setPayloadDeployed(isPayloadDeployed);
      setSatelliteData((current) => current.map((satellite) =>
        satellite.id === data.id ? { ...satellite, ...data } : satellite
      ));
      if (selectedSatelliteId === missionSatelliteId) {
        await fetchMission(selectedSatelliteId);
      }
    }
  };

  return (
    <div className="fixed inset-0 overflow-hidden bg-black text-slate-200 font-sans">

      {/* PIN INFO POPUP */}
      {selectedFeature && (
        <div
          ref={popupRef}
          className="absolute z-50 pointer-events-none transform -translate-x-1/2 -translate-y-full"
          style={{ display: 'none' }} // Controlled by the preRender loop
        >
          <div className="bg-slate-900/90 backdrop-blur-md border border-slate-700 rounded-lg p-4 shadow-xl shadow-black/50 min-w-55">
            <h3 className="text-xs font-bold tracking-widest text-blue-400 border-b border-slate-700 pb-2 mb-2">
              {selectedFeature.name.toUpperCase()}
            </h3>
            <p className="text-sm text-slate-300 font-mono">
              {selectedFeature.description}
            </p>
          </div>
          <div className="w-0 h-0 border-l-8 border-r-8 border-t-8 border-l-transparent border-r-transparent border-t-slate-700 absolute left-1/2 -translate-x-1/2"></div>
        </div>
      )}

      {/* CESIUM OBJECTS (on small screens the globe shrinks to the space above an open bottom sheet, so it stays centered and visible) */}
      <div className={`absolute inset-0 z-0 ${mobileSheetOpen ? "max-xl:bottom-[calc(35vh+4.5rem)]" : ""}`}>
        <Viewer
          full
          // Callback Ref to safely grab the viewer element once Resium mounts it
          ref={(e) => {
            if (e?.cesiumElement && cesiumViewer !== e.cesiumElement) {
              setCesiumViewer(e.cesiumElement);
            }
          }}
          baseLayer={baseLayer}
          timeline={false}
          animation={false}
          baseLayerPicker={false}
          fullscreenButton={false}
          geocoder={false}
          homeButton={false}
          infoBox={false}
          sceneModePicker={false}
          selectionIndicator={false}
          navigationHelpButton={false}
        >
          {/* SATELLITES */}
          {visibleSatellites.map((satellite, index) => (
            <Entity
              key={`satellite-${satellite.id ?? index}`}
              id={`satellite-${satellite.id ?? index}`}
              position={Cartesian3.fromDegrees(satellite.longitude, satellite.latitude, satellite.altitude)}
              name={satellite.name || `Satellite ${index + 1}`}
              description={`A satellite in ${satellite.orbitAltitudeType} orbit on ${/^[aeiou]/i.test(satellite.orbitPathType ?? "") ? "an" : "a"} ${satellite.orbitPathType} path`}
            >
              <ModelGraphics
                uri="/3D Models/AcrimSAT-A.glb"
                minimumPixelSize={64}
                maximumScale={100000}
                scale={2000}
              />
            </Entity>
          ))}

          {/* GROUND STATIONS */}
          {visibleGroundStations.map((station, index) => (
            <Entity
              key={`ground-station-${station.id ?? index}`}
              id={`ground-station-${station.id ?? index}`}
              position={Cartesian3.fromDegrees(station.longitude, station.latitude, station.altitude)}
              name={station.name || `Ground Station ${index + 1}`}
              description={station.description || "A ground station"}
            >
              <BillboardGraphics
                image={JSCPin}
                width={20}
                height={20}
              />
            </Entity>
          ))}

          {/* SCENARIO TARGET ZONES */}
          {scenario?.objectives.filter(objective => ZONE_STYLES[objective.type]).map(objective => (
            <Entity
              key={`objective-${objective.id}`}
              id={`objective-${objective.id}`}
              position={Cartesian3.fromDegrees(objective.parameters.longitude, objective.parameters.latitude)}
              name={ZONE_STYLES[objective.type].name}
              description={objective.description}
            >
              <EllipseGraphics
                semiMajorAxis={objective.parameters.radiusKm * 1000}
                semiMinorAxis={objective.parameters.radiusKm * 1000}
                height={0}
                material={ZONE_STYLES[objective.type].fill}
                outline
                outlineColor={ZONE_STYLES[objective.type].outline}
              />
            </Entity>
          ))}
        </Viewer>
      </div>

      {/* GLOBE NAVIGATION */}
      <GlobeNavigation
        viewer={cesiumViewer}
        focusEntityId={selectedSatelliteId == null ? null : `satellite-${selectedSatelliteId}`}
        className={mobileSheetOpen ? "max-xl:hidden" : ""}
      />

      {/* SMALL-SCREEN PANEL TABS (the panels open as bottom sheets so the globe stays visible) */}
      <div className="absolute bottom-4 left-2 z-20 flex gap-2 xl:hidden" role="group" aria-label="Panels">
        <button
          type="button"
          aria-expanded={mobilePanel === "telemetry"}
          aria-controls="telemetry-panel"
          onClick={() => toggleMobilePanel("telemetry")}
          className={`flex items-center gap-2 rounded border px-3 py-2 text-xs font-bold tracking-wider shadow-lg backdrop-blur-md transition-colors ${mobilePanel === "telemetry" ? "border-blue-400 bg-blue-900/80 text-blue-200" : "border-slate-600 bg-slate-900/80 hover:bg-slate-700"}`}
        >
          TELEMETRY
          {mobilePanel === "telemetry" ? <FaChevronDown aria-hidden="true" className="size-3" /> : <FaChevronUp aria-hidden="true" className="size-3" />}
        </button>
        {scenario && (
          <button
            type="button"
            aria-expanded={mobilePanel === "mission"}
            aria-controls="mission-panel"
            onClick={() => toggleMobilePanel("mission")}
            className={`flex items-center gap-2 rounded border px-3 py-2 text-xs font-bold tracking-wider shadow-lg backdrop-blur-md transition-colors ${mobilePanel === "mission" ? "border-blue-400 bg-blue-900/80 text-blue-200" : "border-slate-600 bg-slate-900/80 hover:bg-slate-700"}`}
          >
            MISSION
            {mobilePanel === "mission" ? <FaChevronDown aria-hidden="true" className="size-3" /> : <FaChevronUp aria-hidden="true" className="size-3" />}
          </button>
        )}
      </div>

      {/* SCENARIO */}
      {scenario && (
        <ScenarioPanel
          scenario={scenario}
          scenarios={scenarios}
          onSelectScenario={selectScenario}
          mission={mission}
          satellite={satelliteData.find(satellite => satellite.id === missionSatelliteId)}
          launching={launching}
          error={scenarioError}
          onLaunch={launchScenarioSatellite}
          onViewDebrief={openDebrief}
          openingDebrief={openingDebrief}
          id="mission-panel"
          className={mobilePanel === "mission" ? "" : "max-xl:hidden"}
        />
      )}
      {!scenario && scenarioError && (
        <div className="absolute top-20 right-4 z-10 w-90 rounded-lg border border-red-500 bg-slate-900/80 p-4 text-xs text-red-400 backdrop-blur-md max-xl:top-32 max-xl:left-2 max-xl:right-2 max-xl:w-auto" role="alert">{scenarioError}</div>
      )}

      {/* MISSION RESULT */}
      {missionFinished && !missionResultDismissed && typeof document !== 'undefined' && createPortal(
        <div className="fixed inset-0 z-10000 grid place-items-center bg-black/50 p-4">
          <div
            role="alertdialog"
            aria-modal="true"
            aria-labelledby="mission-result-title"
            aria-describedby="mission-result-message"
            className={`flex w-[90vw] max-w-sm flex-col gap-4 rounded-lg border-2 bg-slate-900/90 p-6 text-center text-slate-200 shadow-lg backdrop-blur-md ${mission?.status === "COMPLETED" ? "border-green-500" : "border-red-500"}`}
          >
            <h2 id="mission-result-title" className={`text-2xl font-extrabold tracking-widest ${mission?.status === "COMPLETED" ? "text-green-400" : "text-red-400"}`}>
              {mission?.status === "COMPLETED" ? "MISSION COMPLETED" : "MISSION FAILED"}
            </h2>
            <p id="mission-result-message" className="text-sm text-slate-300">
              {mission?.score != null && <span className="block font-mono text-base text-slate-100">Score: {formatNumber(mission.score, 1)}</span>}
              The simulation keeps running. Open the debrief whenever you're ready.
              {isGuest && <span className="mt-2 block text-xs text-amber-300">Guest mode: this result won't be saved or added to the leaderboard.</span>}
            </p>
            <div className="flex flex-col gap-2 sm:flex-row sm:justify-center">
              <button type="button" autoFocus onClick={openDebrief} disabled={openingDebrief} className="rounded border border-blue-500 bg-blue-600 px-4 py-2 text-xs font-bold tracking-wider transition-colors hover:bg-blue-500 disabled:opacity-50">
                {openingDebrief ? "OPENING..." : "VIEW MISSION DEBRIEF"}
              </button>
              <button type="button" onClick={() => setMissionResultDismissed(true)} disabled={openingDebrief} className="rounded border border-slate-600 bg-slate-800 px-4 py-2 text-xs font-bold tracking-wider transition-colors hover:bg-slate-700 disabled:opacity-50">
                KEEP FLYING
              </button>
            </div>
          </div>
        </div>,
        document.body
      )}

      {/* END SESSION CONFIRMATION */}
      {endSessionAction && typeof document !== 'undefined' && createPortal(
        <div className="fixed inset-0 z-10000 grid place-items-center bg-black/80 backdrop-blur-sm p-4">
          <div role="alertdialog" aria-modal="true" aria-labelledby="end-session-title" aria-describedby="end-session-message" className="flex flex-col gap-4 w-[90vw] max-w-sm border border-slate-700 bg-slate-900/80 backdrop-blur-md p-5 text-slate-200 shadow-lg rounded-lg">
            <span id="end-session-title" className="border-b border-slate-700 pb-2 text-xs font-bold tracking-widest text-slate-400">END SESSION?</span>
            <span id="end-session-message" className="text-sm">{endSessionAction} will end this session and clear all data. Are you sure you wish to continue?</span>
            <div className="flex justify-end gap-3">
              <button type="button" autoFocus onClick={() => setEndSessionAction(null)} className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 transition-colors rounded text-xs font-bold tracking-wider">CANCEL</button>
              <button type="button" onClick={() => {
                const action = endSessionAction;
                setEndSessionAction(null);
                if (action === "Leaving guest mode") handleLogout();
                else changeMode();
              }} className="px-4 py-2 border bg-red-600 border-red-500 hover:bg-red-700 transition-colors rounded text-xs font-bold tracking-wider">END SESSION</button>
            </div>
          </div>
        </div>,
        document.body
      )}

      {/* HEADER */}
      <div className="absolute top-0 inset-x-0 z-10 flex min-h-14 flex-wrap items-center justify-between gap-2 border-b border-slate-700 bg-slate-900/80 px-2 py-2 shadow-lg backdrop-blur-md sm:px-6 xl:h-14 xl:flex-nowrap xl:gap-4 xl:py-0">
        <div className="flex flex-1 items-center gap-2 font-bold tracking-widest sm:gap-4 xl:flex-none">
          <button type="button" onClick={() => setEndSessionAction("Going back")} disabled={isChangingMode} className="rounded border border-slate-600 bg-slate-800 px-2 py-2 text-xs font-bold tracking-wider transition-colors hover:bg-slate-700 disabled:opacity-50 sm:px-4">← BACK</button>
          <span className="flex-1 text-center text-xs text-blue-400 sm:text-sm xl:flex-none xl:text-left">ASTRA MISSION CONTROL</span>
        </div>

        {/* COMMAND & CONTROL PANEL */}
        {/* COMMANDS: their own compact row under the title on small screens, inline on wide screens */}
        <div className="order-last grid w-full grid-cols-3 gap-1 sm:gap-2 xl:order-none xl:ml-auto xl:flex xl:w-auto xl:flex-nowrap xl:gap-4">
          <button onClick={toggleSolarPanels} className="rounded border border-slate-600 bg-slate-800 px-1 py-1.5 text-[10px] font-bold leading-tight tracking-wider transition-colors hover:bg-slate-700 sm:px-4 sm:py-2 sm:text-xs xl:shrink-0">TOGGLE SOLAR PANELS</button>
          <button onClick={releasePayload} className="rounded border border-slate-600 bg-slate-800 px-1 py-1.5 text-[10px] font-bold leading-tight tracking-wider transition-colors hover:bg-slate-700 sm:px-4 sm:py-2 sm:text-xs xl:shrink-0">RELEASE PAYLOAD</button>
          {/* <button className="rounded border border-slate-600 bg-slate-800 px-1 py-1.5 text-[10px] font-bold leading-tight tracking-wider transition-colors hover:bg-slate-700 sm:px-4 sm:py-2 sm:text-xs xl:shrink-0">IMPLEMENT BURN</button> */}
          <button onClick={divertPower} disabled={!selectedSatelliteId || !selectedGroundStationId} className="rounded border border-slate-600 bg-slate-800 px-1 py-1.5 text-[10px] font-bold leading-tight tracking-wider transition-colors hover:bg-slate-700 disabled:cursor-not-allowed disabled:opacity-50 sm:px-4 sm:py-2 sm:text-xs xl:shrink-0">DIVERT POWER</button>
        </div>

        {/* SETTINGS MENU (opening it also pauses the simulation) */}
        <div className="flex shrink-0 items-center">
          <>
            <button
              type="button"
              aria-label="Assets and settings"
              title="Create or delete satellites and ground stations, and change display settings"
              aria-expanded={menuOpen}
              disabled={pauseLoading}
              onClick={() => { setMenuOpen(true); togglePause(true); }}
              className="flex shrink-0 items-center gap-2 rounded border border-blue-400/70 bg-slate-800 px-3 py-1.5 text-blue-200 transition-colors hover:bg-slate-700"
            >
              <FaSatellite aria-hidden="true" className="size-4" />
              <span className="text-xs font-bold tracking-wider">ASSETS</span>
              <span aria-hidden="true" className="grid size-4 place-items-center rounded-full bg-blue-500 text-white">
                <FaPlus className="size-2" />
              </span>
            </button>

            {menuOpen && typeof document !== 'undefined' && createPortal(
              <div className="fixed inset-0 z-9999 grid place-items-center bg-black/80 backdrop-blur-sm p-4">
                
                {/* Updated Menu Container with your color, blur, and background styles */}
                <div role="dialog" aria-label="Settings menu" className="flex flex-col gap-6 w-[90vw] max-w-sm border border-slate-700 bg-slate-900/80 backdrop-blur-md p-5 text-slate-200 shadow-lg rounded-lg">
                  
                  {/* ASSETS SECTION */}
                  <div className="flex flex-col shrink-0 gap-3">
                    <h2 className="border-b border-slate-700 pb-2 text-xs font-bold text-slate-400">SATELLITES &amp; GROUND STATIONS</h2>
                    <a href={`/create-satellite?returnTo=${encodeURIComponent(getSimulationReturnPath())}`} className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider text-center">Create Satellite</a>
                    <a href={`/delete-satellite?returnTo=${encodeURIComponent(getSimulationReturnPath())}`} className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider text-center">Delete Satellite</a>
                    <a href={`/create-ground-station?returnTo=${encodeURIComponent(getSimulationReturnPath())}`} className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider text-center">Create Ground Station</a>
                    <a href={`/delete-ground-station?returnTo=${encodeURIComponent(getSimulationReturnPath())}`} className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider text-center">Delete Ground Station</a>
                  </div>

                  {/* DISPLAY SECTION */}
                  <div className="flex flex-col shrink-0">
                    <h2 className="mb-3 border-b border-slate-700 pb-2 text-xs font-bold text-slate-400">DISPLAY</h2>
                    
                    <label className="flex cursor-pointer items-center justify-between py-2 text-sm">
                      <span>Latitude / Longitude Lines</span>
                      <input type="checkbox" checked={showLatLongLines} onChange={(event) => setShowLatLongLines(event.target.checked)} className="size-4 bg-blue-900/50 hover:cursor-pointer"/>
                    </label>
                    
                    <label className="flex cursor-pointer items-center justify-between py-2 text-sm">
                      <span>Satellite Orbit Lines</span>
                      <input type="checkbox" checked={showOrbitLines} onChange={(event) => setShowOrbitLines(event.target.checked)} className="size-4 bg-blue-900/50 hover:cursor-pointer"/>
                    </label>
                  </div>
                  

                  <div className="flex flex-col shrink-0 gap-3 border-t border-slate-700 pt-4">
                    <button type="button" onClick={() => setEndSessionAction("Changing mode")} disabled={isChangingMode} className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 disabled:opacity-50 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider">
                      {isChangingMode ? "CHANGING MODE..." : "CHANGE MODE"}
                    </button>
                    <button type="button" onClick={isGuest ? () => setEndSessionAction("Leaving guest mode") : handleLogout} className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider">
                      {isGuest ? "SIGN IN" : "LOG OUT"}
                    </button>
                  </div>

                  {/* RESUME BUTTON */}
                  <div className="flex justify-center items-center shrink-0">
                    <button
                      onClick={() => { setMenuOpen(false); togglePause(false); }}
                      disabled={pauseLoading}
                      className="px-8 py-3 border bg-blue-900/50 border-blue-400 hover:bg-blue-500 text-blue-200 cursor-pointer transition-colors rounded text-sm font-bold tracking-widest shadow-lg"
                      >
                        RESUME
                    </button>
                  </div>
                </div>
              </div>,
              document.body
            )}
          </>
        </div>
        {sessionActionError && <p role="alert" className="absolute right-6 top-full mt-1 text-xs text-red-400">{sessionActionError}</p>}
      </div>

      {/* TELEMETRY DASHBOARD */}
      <div id="telemetry-panel" className={`absolute top-20 left-4 bottom-10 z-10 flex w-100 flex-col gap-6 overflow-x-hidden overflow-y-auto overscroll-contain rounded-lg border border-slate-700 bg-slate-900/80 p-5 shadow-lg backdrop-blur-md [&>div]:shrink-0 max-xl:top-auto max-xl:bottom-18 max-xl:left-2 max-xl:right-2 max-xl:h-[35vh] max-xl:w-auto max-xl:gap-4 max-xl:p-3 ${mobilePanel === "telemetry" ? "" : "max-xl:hidden"}`}>

        <div>
          <h2 className="text-sm font-bold tracking-widest text-slate-200 mb-3 max-xl:mb-2 max-xl:text-xs">SIMULATION SPEED</h2>
          <div className="flex items-stretch gap-4">
            <PauseButton
              isPaused={isPaused}
              disabled={pauseLoading}
              onToggle={(next) => togglePause(next)}
              className={`px-3 py-1 border rounded cursor-pointer hover:bg-slate-700 disabled:opacity-50 ${isPaused ? "bg-blue-900/50 border-blue-400" : "bg-slate-800 border-slate-600 hover:bg-slate-700"}`}
            />
            <div className="w-px bg-slate-700" aria-hidden="true" />
            <div className="flex gap-2" role="group" aria-label="Simulation speed">
              {[1, 2, 10].map(multiplier => (
                <button key={multiplier} aria-pressed={simulationSpeed === multiplier}
                  disabled={speedPending} onClick={() => changeSimulationSpeed(multiplier)}
                  className={`px-4 py-2 border rounded cursor-pointer text-sm disabled:opacity-50 ${simulationSpeed === multiplier ? "bg-blue-900/50 border-blue-400 hover:bg-blue-500" : "bg-slate-800 border-slate-600 hover:bg-slate-700"}`}>
                  {multiplier}×
                </button>
              ))}
            </div>
          </div>
          {speedPending && <p className="text-xs mt-2" role="status">Updating speed…</p>}
          {speedError && <p className="text-xs text-red-400 mt-2" role="alert">{speedError}</p>}
        </div>

        {/* ASSETS SECTION */}
        <div>
          <div className="flex justify-between border-b border-slate-700 pb-2 mb-3 max-xl:mb-2">
            <h2 className="text-sm font-bold tracking-widest text-slate-200 max-xl:text-xs">ASSETS</h2>
            <div className="flex items-center gap-2">
              {!isFetching && contactStatus?.currentlyVisible === true && (
                <>
                  <div className="w-2.5 h-2.5 rounded-full bg-green-500 shadow-[0_0_8px_rgba(34,197,94,0.8)] animate-pulse"></div>
                  <span className="text-green-400 text-xs font-mono">{timeLeft}</span>
                </>
              )}
              {!isFetching && contactStatus?.currentlyVisible === false && (
                <>
                  <div className="w-2.5 h-2.5 rounded-full bg-red-500 shadow-[0_0_8px_rgba(239,68,68,0.8)]"></div>
                  <span className="text-red-400 text-xs font-mono">T- {timeLeft}</span>
                </>
              )}
            </div>
          </div>
          <div className="grid grid-cols-2 gap-8 max-xl:gap-3">

            {/* Ground Stations */}
            <div className="flex flex-col gap-4">
              {visibleGroundStations.map((data, index) => {
                const isActive = selectedGroundStationId === data.id;
                return (
                  <button
                    onClick={() => handleSwitchGroundStation(data.id)}
                    key={`gs-${index}`}
                    className={`w-full px-4 py-2 border cursor-pointer transition-colors rounded text-xs font-bold tracking-wider text-center ${isActive
                        ? "bg-blue-900/50 border-blue-400 hover:bg-blue-500 text-blue-200"
                        : "bg-slate-800 border-slate-600 hover:bg-slate-700"
                      }`}
                  >
                    {data.name}
                  </button>
                )
              })}
            </div>

            {/* Satellites */}
            <div className="flex flex-col gap-4">
              {visibleSatellites.map((data, index) => {
                const isActive = selectedSatelliteId === data.id;

                return (
                  <button
                    onClick={() => handleSwitchSatellite(data.id)}
                    key={`sat-${index}`}
                    className={`w-full px-4 py-2 border cursor-pointer transition-colors rounded text-xs font-bold tracking-wider text-center ${isActive
                        ? "bg-blue-900/50 border-blue-400 hover:bg-blue-500 text-blue-200"
                        : "bg-slate-800 border-slate-600 hover:bg-slate-700"
                      }`}
                  >
                    {data.name}
                  </button>
                )
              })}
            </div>
          </div>
        </div>

        {/* LIVE TELEMETRY SECTION */}
        <div className="pointer-events-none">
          <h2 className="text-sm font-bold tracking-widest text-slate-200 border-b border-slate-700 pb-2 mb-3 max-xl:mb-2 max-xl:text-xs">LIVE TELEMETRY</h2>
          {(() => {
            const activeData = satelliteData.find(s => s.id === selectedSatelliteId);

            if (!activeData) {
              return <div className="text-xs text-slate-500 italic mt-4">No satellite selected...</div>;
            }

            return (
              <div className="flex flex-col gap-2 font-mono text-sm max-xl:grid max-xl:grid-cols-2 max-xl:gap-x-4 max-xl:gap-y-1.5 max-xl:text-xs">
                <div className="flex justify-between">
                  <span className="text-slate-400">VELOCITY:</span>
                  <span>{formatNumber(activeData.velocity, 2)} m/s</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-400">ALTITUDE:</span>
                  <span>{formatNumber(activeData.altitude, 2)} m</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-400">LATITUDE:</span>
                  <span>{activeData.latitude?.toFixed(4) ?? 0}°</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-400">LONGITUDE:</span>
                  <span>{activeData.longitude?.toFixed(4) ?? 0}°</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-400">TEMPERATURE:</span>
                  <span className="text-green-400">{activeData.temperature ?? 0} °C</span>
                </div>

                <div className="flex items-center gap-3 w-full">
                  <span className="w-20 shrink-0 text-slate-400 font-medium max-xl:w-auto">BATTERY:</span>
                  <div className="relative flex-1 bg-slate-500 rounded-full h-5 overflow-hidden">
                    <div className="bg-green-400 h-full rounded-full" style={{ width: `${activeData.batteryLevel?.toFixed(1) ?? 100}%` }}></div>
                    <span className="absolute inset-0 flex items-center justify-center text-xs font-bold text-white drop-shadow-md">{formatNumber(activeData.batteryLevel ?? 100, 1)}%</span>
                  </div>
                </div>

                <div className="flex items-center gap-3 w-full">
                  <span className="w-20 shrink-0 text-slate-400 font-medium max-xl:w-auto">FUEL:</span>
                  <div className="relative flex-1 bg-slate-500 rounded-full h-5 overflow-hidden">
                    <div className="bg-green-400 h-full rounded-full" style={{ width: `${activeData.fuelLevel?.toFixed(1) ?? 100}%` }}></div>
                    <span className="absolute inset-0 flex items-center justify-center text-xs font-bold text-white drop-shadow-md">{formatNumber(activeData.fuelLevel ?? 100, 1)}%</span>
                  </div>
                </div>
                {/* DIAGNOSTICS SECTION */}
                <div className="pointer-events-none max-xl:col-span-2 max-xl:mt-2">
                  <h2 className="text-sm font-bold tracking-widest text-slate-200 border-b border-slate-700 pb-2 mb-3 max-xl:mb-2 max-xl:text-xs">DIAGNOSTICS</h2>
                  <ul className="flex flex-col gap-2 font-mono text-xs text-slate-300">
                    <li>&gt; Solar Array: <span id="solar-panel-status" className={solarPanelsDeployed ? "text-green-400" : "text-yellow-400"}>{solarPanelsDeployed ? "DEPLOYED" : "RETRACTED"}</span></li>
                    <li>&gt; Payload: <span className={payloadDeployed ? "text-green-400" : "text-yellow-400"}>{payloadDeployed ? "RELEASED" : "SECURED"}</span></li>
                    <li>&gt; Power Source: <span className={activeData.activePowerSource === "FUEL" ? "text-amber-400" : "text-yellow-300"}>{activeData.activePowerSource ?? "BATTERY"}</span></li>
                  </ul>
                </div>
              </div>
            );
          })()}
        </div>


      </div>
    </div>
  );
}

const missionControlPaths = new Set([
  "/mission-control",
  "/create-satellite",
  "/delete-satellite",
  "/create-ground-station",
  "/delete-ground-station"
]);

export function isMissionControlRoute(path: string): boolean {
  return missionControlPaths.has(path);
}

function MissionControl() {
  const path = window.location.pathname;

  if (path === "/create-satellite") return <CreateSatellite />;
  if (path === "/delete-satellite") return <DeleteSatellite />;
  if (path === "/create-ground-station") return <CreateGroundStation />;
  if (path === "/delete-ground-station") return <DeleteGroundStation />;

  return <Main />;
}

export default MissionControl;