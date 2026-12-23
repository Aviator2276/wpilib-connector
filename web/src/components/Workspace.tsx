import { useRef, useState, type PointerEvent, type ReactNode } from "react";
import { api } from "../lib/base";

type Pane = "sim" | "scope";
type Edge = "left" | "right" | "top" | "bottom";
const names = { sim: "WPILib Sim", scope: "AdvantageScope" };

function Icon({ path }: { path: string }) {
  return (
    <svg aria-hidden="true" width="16" height="16" viewBox="0 0 16 16" fill="none"
      stroke="currentColor" strokeWidth="1.4" strokeLinejoin="round" strokeLinecap="round">
      <path d={path} />
    </svg>
  );
}

// Split into two standalone tabs. Navigating away releases the original HAL
// client; merely hiding the original canvas would leave two input sources.
function splitTabs(pane: Pane) {
  const sim = api("?view=sim");
  const scope = api("scope/");
  const tab = window.open("about:blank", "_blank");
  if (!tab) return false;
  tab.opener = null;
  tab.location.replace(pane === "sim" ? sim : scope);
  location.replace(pane === "sim" ? scope : sim);
  return true;
}

export function Workspace({ children, scope, status }: {
  children: ReactNode;
  scope: ReactNode;
  status: ReactNode;
}) {
  const area = useRef<HTMLDivElement>(null);
  const [stack, setStack] = useState(() => matchMedia("(max-width: 760px)").matches);
  const [reverse, setReverse] = useState(false);
  const [size, setSize] = useState(50);
  const [solo, setSolo] = useState<Pane | null>(null);
  const [blocked, setBlocked] = useState(false);
  const [edge, setEdge] = useState<Edge | null>(null);
  const drag = useRef<{ x: number; y: number } | null>(null);
  const both = !!scope && !solo;
  const resize = (n: number) => setSize(Math.max(20, Math.min(80, n)));

  function arrange(vertical: boolean) {
    setStack(vertical);
    setSolo(null);
    setSize(50);
  }

  function move(e: PointerEvent) {
    const origin = drag.current;
    if (!origin || Math.hypot(e.clientX - origin.x, e.clientY - origin.y) < 6) return;
    const rect = area.current!.getBoundingClientRect();
    const x = (e.clientX - rect.left) / rect.width - 0.5;
    const y = (e.clientY - rect.top) / rect.height - 0.5;
    setEdge(Math.abs(x) > Math.abs(y) ? (x < 0 ? "left" : "right") : (y < 0 ? "top" : "bottom"));
  }

  function control(pane: Pane, other: Pane) {
    const visible = solo !== other;
    const label = solo === pane ? "Show both panes" : `${visible ? "Hide" : "Show"} ${names[pane]}`;
    const open = `Open ${names[pane]} in a new tab`;
    return (
      <div className="pane-control">
        <button type="button" aria-pressed={visible} aria-label={label}
          title={label}
          onClick={() => setSolo(visible && both ? other : null)}>
          {names[pane]}
        </button>
        <span className="grip" title={`Drag ${names[pane]} to an edge to tile`}
          onPointerDown={(e) => {
            if (e.button !== 0 || !e.isPrimary) return;
            e.currentTarget.setPointerCapture(e.pointerId);
            drag.current = { x: e.clientX, y: e.clientY };
          }}
          onPointerMove={move}
          onPointerUp={() => {
            if (!edge) return;
            arrange(edge === "top" || edge === "bottom");
            setReverse((edge === "left" || edge === "top") !== (pane === "sim"));
          }}
          onLostPointerCapture={() => { drag.current = null; setEdge(null); }}>
          <Icon path="M6 3v.5M10 3v.5M6 8v.5M10 8v.5M6 13v.5M10 13v.5" />
        </span>
        <button type="button" aria-label={open} title={`${open} · Disable the robot first. Both tools reload in separate tabs.`}
          onClick={() => setBlocked(!splitTabs(pane))}>
          <Icon path="M7 3H2v11h11V9M8 8l6-6M9 2h5v5" />
        </button>
      </div>
    );
  }

  return (
    <div className="flex min-w-0 flex-1 flex-col">
      {scope && (
        <nav className="workspace-bar" aria-label="Workspace">
          {control("sim", "scope")}
          {control("scope", "sim")}
          {solo !== "scope" && status}
          <div className="layout-buttons ml-auto flex">
            <button type="button" title="Tile side by side" aria-label="Tile side by side"
              aria-pressed={both && !stack} onClick={() => arrange(false)}>
              <Icon path="M1.5 2.5h13v11h-13zM8 3v10" />
            </button>
            <button type="button" title="Stack vertically" aria-label="Stack vertically"
              aria-pressed={both && stack} onClick={() => arrange(true)}>
              <Icon path="M1.5 2.5h13v11h-13zM2 8h12" />
            </button>
            <button type="button" title="Swap panes" aria-label="Swap panes"
              disabled={!both} onClick={() => setReverse(!reverse)}>
              <Icon path="M2 5h12l-3-3M14 11H2l3 3" />
            </button>
          </div>
        </nav>
      )}
      {blocked && <p role="alert" className="bg-glass-window px-2 py-1 text-sm">
        Allow pop-ups for this workspace, then try again.
        <button className="ml-3 underline" onClick={() => setBlocked(false)}>Dismiss</button>
      </p>}
      <div ref={area} className={`tiles ${stack ? "stack" : ""}`}>
        <div className={`tile ${solo === "scope" ? "invisible absolute inset-0" : ""}`}
          style={{ order: reverse ? 2 : 0, flexGrow: reverse ? 100 - size : size }}>
          {children}
        </div>
        {both && (
          <div className="divider" role="separator" tabIndex={0} aria-label="Resize panes"
            title="Drag to resize · Double-click to equalize"
            aria-orientation={stack ? "horizontal" : "vertical"}
            aria-valuemin={20} aria-valuemax={80} aria-valuenow={Math.round(size)}
            onDoubleClick={() => resize(50)}
            onPointerDown={(e) => e.currentTarget.setPointerCapture(e.pointerId)}
            onPointerMove={(e) => {
              if (!e.currentTarget.hasPointerCapture(e.pointerId)) return;
              const box = area.current!.getBoundingClientRect();
              resize(100 * (stack ? (e.clientY - box.top) / box.height : (e.clientX - box.left) / box.width));
            }}
            onKeyDown={(e) => {
              if (e.key === (stack ? "ArrowUp" : "ArrowLeft")) resize(size - 5);
              else if (e.key === (stack ? "ArrowDown" : "ArrowRight")) resize(size + 5);
              else if (e.key === "Enter") resize(50);
              else return;
              e.preventDefault();
            }}
          />
        )}
        {scope && <div className="tile" hidden={solo === "sim"}
          style={{ order: reverse ? 0 : 2, flexGrow: reverse ? size : 100 - size }}>
          {scope}
        </div>}
        {edge && <div className={`drop-zone ${edge}`} />}
      </div>
    </div>
  );
}
