import { useEffect, useRef, useState } from "react";
import { Cartesian3, Math as CesiumMath, Matrix4, type Camera, type Viewer } from "cesium";
import {
  FaArrowDown,
  FaArrowLeft,
  FaArrowRight,
  FaArrowUp,
  FaHome,
  FaMinus,
  FaPlus,
  FaQuestion,
  FaSatellite,
} from "react-icons/fa";

const EARTH_RADIUS_M = 6_371_000;
// Height used when zooming back out to see the whole globe
const OVERVIEW_HEIGHT_M = 20_000_000;
// Furthest the camera may get from its target, so the Earth never shrinks to a dot
const MAX_ZOOM_DISTANCE_M = 80_000_000;
// Each zoom step moves this fraction of the current distance to the target
const ZOOM_FRACTION = 0.3;
const ROTATE_STEP_DEG = 5;

type GlobeNavigationProps = {
  viewer: Viewer | null;
  // Cesium entity ID of the selected satellite, if any, so the camera can lock back onto it
  focusEntityId: string | null;
  className?: string;
};

type RotateDirection = "left" | "right" | "up" | "down";

const isLocked = (camera: Camera) => !Matrix4.equals(camera.transform, Matrix4.IDENTITY);

// Distance from the camera to whatever it orbits: the tracked satellite, or the ground below
function distanceToTarget(camera: Camera): number {
  return isLocked(camera) ? Cartesian3.magnitude(camera.position) : camera.positionCartographic.height;
}

// The camera actions live outside the component: they drive Cesium's own mutable objects, not React state

function zoom(viewer: Viewer, direction: "in" | "out") {
  const camera = viewer.camera;
  camera.cancelFlight();
  const distance = distanceToTarget(camera);
  if (direction === "in") {
    camera.zoomIn(distance * ZOOM_FRACTION);
  } else {
    camera.zoomOut(Math.max(0, Math.min(distance * ZOOM_FRACTION, MAX_ZOOM_DISTANCE_M - distance)));
  }
}

function rotate(viewer: Viewer, direction: RotateDirection) {
  const camera = viewer.camera;
  camera.cancelFlight();
  // Smaller steps close to the ground so the view doesn't jump hundreds of kilometres
  const scale = isLocked(camera) ? 1 : Math.min(1, Math.max(0.01, distanceToTarget(camera) / EARTH_RADIUS_M));
  const angle = CesiumMath.toRadians(ROTATE_STEP_DEG * scale);
  if (direction === "left") camera.rotateLeft(angle);
  if (direction === "right") camera.rotateRight(angle);
  // Inverted so "up" brings the area north of the view into sight, like dragging the globe down
  if (direction === "up") camera.rotateDown(angle);
  if (direction === "down") camera.rotateUp(angle);
}

// Stop following any satellite and pull back to a whole-globe view over the current spot
function resetView(viewer: Viewer) {
  const camera = viewer.camera;
  camera.cancelFlight();
  viewer.selectedEntity = undefined;
  camera.lookAtTransform(Matrix4.IDENTITY);
  const { longitude, latitude } = camera.positionCartographic;
  camera.flyTo({ destination: Cartesian3.fromRadians(longitude, latitude, OVERVIEW_HEIGHT_M), duration: 1.5 });
}

// Re-select the satellite so the existing selection handler flies to it and locks on again
function focusSatellite(viewer: Viewer, focusEntityId: string | null) {
  if (!focusEntityId) return;
  const entity = viewer.entities.getById(focusEntityId);
  if (!entity) return;
  if (viewer.selectedEntity === entity) viewer.selectedEntity = undefined;
  viewer.selectedEntity = entity;
}

function limitZoomOut(viewer: Viewer) {
  viewer.scene.screenSpaceCameraController.maximumZoomDistance = MAX_ZOOM_DISTANCE_M;
}

const KEY_ACTIONS: Record<string, (viewer: Viewer, focusEntityId: string | null) => void> = {
  ArrowLeft: viewer => rotate(viewer, "left"), a: viewer => rotate(viewer, "left"),
  ArrowRight: viewer => rotate(viewer, "right"), d: viewer => rotate(viewer, "right"),
  ArrowUp: viewer => rotate(viewer, "up"), w: viewer => rotate(viewer, "up"),
  ArrowDown: viewer => rotate(viewer, "down"), s: viewer => rotate(viewer, "down"),
  "+": viewer => zoom(viewer, "in"), "=": viewer => zoom(viewer, "in"),
  "-": viewer => zoom(viewer, "out"), _: viewer => zoom(viewer, "out"),
  h: viewer => resetView(viewer),
  f: focusSatellite,
};

const isTypingTarget = (target: EventTarget | null) =>
  target instanceof HTMLElement
  && (target.isContentEditable || ["INPUT", "SELECT", "TEXTAREA"].includes(target.tagName));

const buttonClass = "grid h-9 w-9 place-items-center rounded border border-slate-600 bg-slate-800 text-sm font-bold text-slate-100 transition-colors hover:border-blue-400 hover:bg-slate-700 disabled:cursor-not-allowed disabled:opacity-40";

// On-screen and keyboard controls for moving around the globe
export default function GlobeNavigation({ viewer, focusEntityId, className = "" }: GlobeNavigationProps) {
  const [showHelp, setShowHelp] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);

  // Close the help card on any click outside the controls, or on Escape
  useEffect(() => {
    if (!showHelp) return;

    const onPointerDown = (event: PointerEvent) => {
      if (!containerRef.current?.contains(event.target as Node)) setShowHelp(false);
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") setShowHelp(false);
    };

    // Capture phase so clicks on the globe still count even if Cesium stops them from bubbling
    document.addEventListener("pointerdown", onPointerDown, true);
    document.addEventListener("keydown", onKeyDown);
    return () => {
      document.removeEventListener("pointerdown", onPointerDown, true);
      document.removeEventListener("keydown", onKeyDown);
    };
  }, [showHelp]);

  useEffect(() => {
    if (viewer) limitZoomOut(viewer);
  }, [viewer]);

  useEffect(() => {
    if (!viewer) return;

    const onKeyDown = (event: KeyboardEvent) => {
      if (event.ctrlKey || event.metaKey || event.altKey || isTypingTarget(event.target)) return;
      const action = KEY_ACTIONS[event.key.length === 1 ? event.key.toLowerCase() : event.key];
      if (!action) return;
      event.preventDefault();
      action(viewer, focusEntityId);
    };

    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [viewer, focusEntityId]);

  if (!viewer) return null;

  return (
    <div ref={containerRef} className={`absolute bottom-4 right-4 z-20 flex flex-col items-end gap-2 max-xl:right-2 ${className}`}>
      {showHelp && (
        <div id="globe-controls-help" className="w-72 max-w-[calc(100vw-1rem)] rounded-lg border border-slate-700 bg-slate-900/90 p-4 text-xs text-slate-200 shadow-lg backdrop-blur-md">
          <h2 className="mb-2 border-b border-slate-700 pb-2 font-bold tracking-widest text-slate-400">GLOBE CONTROLS</h2>
          <dl className="grid grid-cols-[auto_1fr] gap-x-3 gap-y-1.5">
            <dt className="font-mono text-blue-300">Drag</dt><dd>Spin the globe / orbit the satellite</dd>
            <dt className="font-mono text-blue-300">Scroll / pinch</dt><dd>Zoom in and out</dd>
            <dt className="font-mono text-blue-300">Ctrl + drag</dt><dd>Tilt the view (two-finger drag on touch)</dd>
            <dt className="font-mono text-blue-300">Click / tap</dt><dd>Fly to a satellite or ground station</dd>
            <dt className="font-mono text-blue-300">Arrows / WASD</dt><dd>Rotate</dd>
            <dt className="font-mono text-blue-300">+ / −</dt><dd>Zoom</dd>
            <dt className="font-mono text-blue-300">H</dt><dd>Whole-globe view (stops following)</dd>
            <dt className="font-mono text-blue-300">F</dt><dd>Follow the selected satellite</dd>
          </dl>
        </div>
      )}

      <div className="flex items-center gap-2 rounded-lg border border-slate-700 bg-slate-900/80 p-2 shadow-lg backdrop-blur-md max-xl:flex-col max-xl:gap-1 max-xl:p-1.5">
        {/* Arrow pad is hidden on small screens, where dragging the globe rotates it */}
        <div className="grid grid-cols-3 gap-1 max-xl:hidden">
          <span />
          <button type="button" className={buttonClass} onClick={() => rotate(viewer, "up")} aria-label="Rotate up" title="Rotate up (↑ / W)">
            <FaArrowUp aria-hidden="true" />
          </button>
          <span />
          <button type="button" className={buttonClass} onClick={() => rotate(viewer, "left")} aria-label="Rotate left" title="Rotate left (← / A)">
            <FaArrowLeft aria-hidden="true" />
          </button>
          <button type="button" className={buttonClass} onClick={() => resetView(viewer)} aria-label="Whole-globe view" title="Whole-globe view (H)">
            <FaHome aria-hidden="true" />
          </button>
          <button type="button" className={buttonClass} onClick={() => rotate(viewer, "right")} aria-label="Rotate right" title="Rotate right (→ / D)">
            <FaArrowRight aria-hidden="true" />
          </button>
          <span />
          <button type="button" className={buttonClass} onClick={() => rotate(viewer, "down")} aria-label="Rotate down" title="Rotate down (↓ / S)">
            <FaArrowDown aria-hidden="true" />
          </button>
          <span />
        </div>

        <div className="flex flex-col gap-1">
          <button type="button" className={buttonClass} onClick={() => zoom(viewer, "in")} aria-label="Zoom in" title="Zoom in (+)">
            <FaPlus aria-hidden="true" />
          </button>
          <button type="button" className={buttonClass} onClick={() => zoom(viewer, "out")} aria-label="Zoom out" title="Zoom out (−)">
            <FaMinus aria-hidden="true" />
          </button>
          <button type="button" className={buttonClass} onClick={() => focusSatellite(viewer, focusEntityId)} disabled={!focusEntityId} aria-label="Follow selected satellite" title="Follow selected satellite (F)">
            <FaSatellite aria-hidden="true" />
          </button>
          <button type="button" className={`${buttonClass} xl:hidden`} onClick={() => resetView(viewer)} aria-label="Whole-globe view" title="Whole-globe view (H)">
            <FaHome aria-hidden="true" />
          </button>
        </div>

        <button
          type="button"
          className={`${buttonClass} self-start max-xl:self-auto`}
          onClick={() => setShowHelp(open => !open)}
          aria-expanded={showHelp}
          aria-controls="globe-controls-help"
          aria-label="Show globe controls"
          title="Globe controls"
        >
          <FaQuestion aria-hidden="true" />
        </button>
      </div>
    </div>
  );
}
