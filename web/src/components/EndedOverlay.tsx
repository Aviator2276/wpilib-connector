import { StatusWindow } from "./StatusCard";

/** Dims the canvas after the robot program exits; the last frame stays visible. */
export function EndedOverlay() {
  return (
    <StatusWindow title="Simulation ended" overlay>
      The robot program stopped. This page reconnects when you start it again.
    </StatusWindow>
  );
}
