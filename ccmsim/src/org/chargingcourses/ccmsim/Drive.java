package org.chargingcourses.ccmsim;

/** Symmetric, first-order differential drive. SI units, positive yaw counterclockwise. */
public final class Drive {
  public record Config(double trackMeters, double metersPerSecondPerVolt, double responseSeconds) {
    public Config {
      positive("drive track (m)", trackMeters);
      positive("drive gain (m/s/V)", metersPerSecondPerVolt);
      positive("drive response (s)", responseSeconds);
    }
  }

  public record State(double x, double y, double yaw, double leftMeters, double rightMeters,
                      double leftMps, double rightMps) {}

  static double finite(String role, double value) {
    if (!Double.isFinite(value)) throw new IllegalArgumentException(role + ": supply a finite value");
    return value;
  }

  static void positive(String role, double value) {
    if (finite(role, value) <= 0) throw new IllegalArgumentException(role + ": use a positive value");
  }

  /** Applied side voltages, after sign, saturation and inhibit. No follower inference. */
  public static State advance(Config config, State from, double leftV, double rightV, double dt) {
    positive("step seconds", dt);
    if (dt > 0.1) throw new IllegalArgumentException("step: use seconds, at most 0.1");
    double gain = config.metersPerSecondPerVolt;
    double tau = config.responseSeconds;
    double alpha = -Math.expm1(-dt / tau);
    double l = finite("left volts", leftV) * gain;
    double r = finite("right volts", rightV) * gain;
    double dl = l * dt + (from.leftMps - l) * tau * alpha;
    double dr = r * dt + (from.rightMps - r) * tau * alpha;
    double yaw = from.yaw + (dr - dl) / config.trackMeters;
    double mid = (yaw + from.yaw) / 2;
    double distance = (dl + dr) / 2;
    return new State(from.x + distance * Math.cos(mid), from.y + distance * Math.sin(mid), yaw,
        from.leftMeters + dl, from.rightMeters + dr,
        from.leftMps + (l - from.leftMps) * alpha, from.rightMps + (r - from.rightMps) * alpha);
  }

  private Drive() {}
}
