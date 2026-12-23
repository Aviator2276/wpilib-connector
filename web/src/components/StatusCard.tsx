import type { ReactNode } from "react";
import type { StatusState } from "../lib/status";
import { Dot } from "./Dot";

function Row({ ok, waiting, children }: { ok: boolean; waiting: boolean; children: ReactNode }) {
  return (
    <li className="flex items-center gap-2 py-0.5">
      <Dot
        tone={ok ? "ok" : waiting ? "wait" : "off"}
        label={ok ? "connected" : waiting ? "connecting" : "not connected"}
      />
      <span className={ok ? "text-glass-text" : "text-glass-muted"}>{children}</span>
    </li>
  );
}

export function StatusWindow({ title, children, overlay = false }: {
  title: string; children: ReactNode; overlay?: boolean;
}) {
  return (
    <div className={`absolute inset-0 z-20 flex overflow-auto p-2 ${overlay ? "bg-black/55" : "bg-glass-backdrop"}`}>
      <section
        aria-live="polite"
        className="m-auto w-full max-w-[26rem] min-w-0 overflow-hidden rounded border border-glass-border bg-glass-window wrap-anywhere"
      >
        <h1 className="border-b border-glass-border bg-glass-title px-3 py-1.5 text-sm font-semibold">{title}</h1>
        <div className="p-3 text-[13px] leading-5">{children}</div>
      </section>
    </div>
  );
}

/** Shown instead of the canvas until a simulation is running and connected. */
export function StatusCard({
  state,
  loading,
  error,
}: {
  state: StatusState;
  loading: boolean;
  error: string | null;
}) {
  const { status, daemonUp } = state;

  if (error) {
    return (
      <StatusWindow title="The Sim GUI could not start">
        <p className="text-glass-muted">{error}</p>
        <button
          type="button"
          onClick={() => location.reload()}
          className="mt-4 rounded bg-glass-header px-3 py-1.5 font-medium hover:bg-glass-accent focus-visible:outline-2 focus-visible:outline-white"
        >
          Reload
        </button>
      </StatusWindow>
    );
  }

  if (!status || !daemonUp) {
    return (
      <StatusWindow title="WPILib Simulator">
        <p className="text-glass-muted">
          {daemonUp ? "Connecting to the workspace…" : "The workspace is not answering. Retrying…"}
        </p>
      </StatusWindow>
    );
  }

  const running = status.sim.running;
  return (
    <StatusWindow title={loading ? "Loading Sim GUI…" : running ? "Connecting to robot…" : "No simulation running"}>
      {!running && (
        <>
          <p>
            In VS Code, choose <strong>WPILib: Simulate Robot Code</strong> or run this in your robot project:
          </p>
          <pre className="my-2 overflow-x-auto rounded-xs bg-glass-backdrop px-2 py-1.5 font-mono">
            ./gradlew {status.config.bundles[0]?.startsWith("2027.") ? "run" : "simulateJava"}
          </pre>
          <p className="text-glass-muted">
            Projects are in <code>{status.config.projectsDir}</code>. This page connects automatically.
          </p>
        </>
      )}
      <ul className={running ? "" : "mt-2 border-t border-white/15 pt-2"}>
        <Row ok={running} waiting={false}>
          Robot program{running && status.sim.project ? `: ${status.sim.project}` : ""}
        </Row>
        <Row ok={status.nt.up} waiting={running}>
          NetworkTables
        </Row>
        <Row ok={status.hal.up} waiting={running}>
          Hardware (HAL)
        </Row>
        {loading && (
          <Row ok={false} waiting>
            Loading the Sim GUI
            {status.sim.bundle ? ` for WPILib ${status.sim.bundle}` : ""}
          </Row>
        )}
      </ul>
    </StatusWindow>
  );
}
