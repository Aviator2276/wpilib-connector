package frc.robot;

import java.util.Arrays;
import org.wpilib.math.geometry.Pose3d;
import org.wpilib.math.geometry.Rotation3d;

/** Simplified practice physics in meters. One piece fits in the intake. */
final class PracticeField {
  private static final double DT = 0.02;
  private static final double FLOOR = 0.075;
  private static final class Piece {
    double x, y, z = FLOOR, vx, vy, vz;

    Piece(double x, double y) {
      this.x = x;
      this.y = y;
    }
  }

  private final Piece[] pieces = {new Piece(1, 0), new Piece(1, 1), new Piece(1, -1)};
  private Piece held;

  boolean loaded() {
    return held != null;
  }

  void step(double x, double y, double yaw, double speed, boolean collect, boolean shoot) {
    double c = Math.cos(yaw), s = Math.sin(yaw);
    for (Piece p : pieces) {
      if (p == held) continue;
      if (p.z > FLOOR) {
        p.x += DT * p.vx;
        p.y += DT * p.vy;
        p.z = Math.max(FLOOR, p.z + DT * (p.vz - 0.5 * 9.81 * DT));
        p.vz -= 9.81 * DT;
      } else if (collect && !shoot && held == null
          && Math.hypot(p.x - x - 0.45 * c, p.y - y - 0.45 * s) < 0.28) {
        held = p;
      }
    }
    if (held == null) return;
    held.x = x + 0.25 * c;
    held.y = y + 0.25 * s;
    held.z = 0.5;
    if (shoot) {
      held.vx = (speed + 3) * c;
      held.vy = (speed + 3) * s;
      held.vz = 5;
      held = null;
    }
  }

  Pose3d[] poses() {
    return Arrays.stream(pieces)
        .map(p -> new Pose3d(p.x, p.y, p.z, new Rotation3d()))
        .toArray(Pose3d[]::new);
  }
}
