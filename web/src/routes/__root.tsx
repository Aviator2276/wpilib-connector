import { Outlet, createRootRoute } from "@tanstack/react-router";
import { useEffect, useRef, useState } from "react";
import { CameraDrawer } from "../components/CameraDrawer";
import { EndedOverlay } from "../components/EndedOverlay";
import { FilePicker } from "../components/FilePicker";
import { StatusCard } from "../components/StatusCard";
import { StatusPill } from "../components/StatusPill";
import { Workspace } from "../components/Workspace";
import { startSimGui, useGui } from "../lib/simgui";
import { useStatus } from "../lib/status";
import { useUi } from "../lib/ui";
import { api } from "../lib/base";

// How long to wait for the HAL link before starting the GUI with
// NetworkTables only (a project can opt out of the HAL extension).
const HAL_WAIT_MS = 4000;

export const Route = createRootRoute({ component: Root });

function ScopePane() {
  const host = useRef<HTMLDivElement>(null);
  const [scale, setScale] = useState(1);
  useEffect(() => {
    // Lite switches to a size warning below 800 by 400 CSS pixels.
    const observer = new ResizeObserver(([entry]) => {
      if (!entry) return;
      const { width, height } = entry.contentRect;
      if (width && height) setScale(Math.min(1, width / 810, height / 410));
    });
    observer.observe(host.current!);
    return () => observer.disconnect();
  }, []);
  return (
    <div ref={host} className="size-full overflow-hidden">
      <iframe
        title="AdvantageScope Lite"
        src={api("scope/")}
        style={{
          width: `${100 / scale}%`,
          height: `${100 / scale}%`,
          transform: `scale(${scale})`,
          transformOrigin: "top left",
        }}
      />
    </div>
  );
}

function Root() {
  const state = useStatus();
  const gui = useGui();
  const ui = useUi();
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const { status } = state;
  const running = status?.sim.running ?? false;
  const [available, setAvailable] = useState(false);
  useEffect(() => {
    if (new URLSearchParams(location.search).get("view") === "sim") return;
    fetch(api("scope/index.html"), { method: "HEAD" })
      .then((r) => setAvailable(r.ok))
      .catch(() => setAvailable(false));
  }, []);

  // HAL_WAIT_MS after the robot program appears, stop waiting for the HAL.
  const [halWaitOver, setHalWaitOver] = useState(false);
  useEffect(() => {
    if (!running) {
      setHalWaitOver(false);
      return;
    }
    const t = setTimeout(() => setHalWaitOver(true), HAL_WAIT_MS);
    return () => clearTimeout(t);
  }, [running]);

  // Start the GUI once the robot is there and its links are up.
  const ready = running && status!.nt.up && (status!.hal.up || halWaitOver);
  useEffect(() => {
    if (ready && gui.phase === "idle" && canvasRef.current && status) {
      void startSimGui(canvasRef.current, status);
    }
  }, [ready, gui.phase, status]);

  // The module holds the state of one robot run (devices, layout, project).
  // When a new run starts, begin again from a clean page.
  const started = gui.phase === "running";
  useEffect(() => {
    if (started && running && status!.sim.startedAt !== gui.startedAt) {
      location.reload();
    }
  }, [started, running, status, gui.startedAt]);

  const showCard = gui.phase !== "running";
  const ended = started && !running;

  return (
    <div className="flex size-full">
      <Workspace
        scope={available && <ScopePane />}
        status={started && status && <StatusPill status={status} toolbar />}
      >
        <main className="relative h-full min-w-0 flex-1">
          <div id="simgui-host" className="absolute inset-0">
            <canvas
              id="simgui-canvas"
              ref={canvasRef}
              tabIndex={0}
              aria-label="WPILib Robot Simulation GUI"
              onContextMenu={(e) => e.preventDefault()}
            />
          </div>
          {showCard && (
            <StatusCard state={state} loading={gui.phase === "loading"} error={gui.error} />
          )}
          {ended && <EndedOverlay />}
          {!available && started && status && <StatusPill status={status} />}
        </main>
        {ui.drawerOpen && started && status && (
          <CameraDrawer cameras={status.cameras} width={ui.drawerWidth} />
        )}
      </Workspace>
      <Outlet />
      {gui.dialog && <FilePicker key={gui.dialog.id} request={gui.dialog} />}
    </div>
  );
}
