package frc.robot;

import java.util.*;
import org.chargingcourses.ccmsim.Session;
import org.chargingcourses.ccmsim.Session.*;
import org.wpilib.math.geometry.*;
import org.wpilib.networktables.*;

/** Optional viewer. No subscribers or writes back to the simulation. */
final class Viewer implements AutoCloseable {
  private final StructPublisher<Pose3d> robot;
  private final StructArrayPublisher<Pose3d> fuel;
  private final StructArrayPublisher<Pose3d> components;
  private final IntegerArrayPublisher score;
  private final NetworkTableInstance nt;
  private final NetworkTable table;
  private final Map<String, NetworkTableEntry> entries = new HashMap<>();

  Viewer(NetworkTableInstance nt, String poses, String diagnostics) {
    this.nt = nt;
    var pose = nt.getStructTopic(poses + "/Robot", Pose3d.struct);
    var pieces = nt.getStructArrayTopic(poses + "/Fuel", Pose3d.struct);
    var parts = nt.getStructArrayTopic(poses + "/Components", Pose3d.struct);
    var totals = nt.getIntegerArrayTopic(poses + "/Robot/Score");
    table = nt.getTable(diagnostics);
    if (pose.exists() || pieces.exists() || parts.exists() || totals.exists() || table.getTopic("model").exists())
      throw new IllegalStateException("viewer: choose unused pose and diagnostic namespaces");
    robot = pose.publish();
    fuel = pieces.publish();
    components = parts.publish();
    score = totals.publish();
    entry("model").setString("ccmsim 0.3.0-dev.1 / demo");
    entry("Rollers/.type").setString("Mechanism2d");
    entry("Rollers/dims").setDoubleArray(new double[]{4, 2});
    entry("Rollers/backgroundColor").setString("#20252B");
    axis("Shared", 1, "#FFAB40");
    axis("Feeder", 3, "#55CCFF");
  }

  private NetworkTableEntry entry(String key) {
    return entries.computeIfAbsent(key, table::getEntry);
  }

  private void axis(String role, double x, String color) {
    String root = "Rollers/" + role + "/";
    entry(root + "x").setDouble(x);
    entry(root + "y").setDouble(1);
    entry(root + "Speed/color").setString(color);
    entry(root + "Speed/weight").setDouble(12);
    entry(root + "Speed/angle").setDouble(0);
  }

  private void speed(String role, double speed) {
    entry(role + "RadPerSec").setDouble(speed);
    String line = "Rollers/" + role + "/Speed/";
    entry(line + "angle").setDouble(speed < 0 ? 180 : 0);
    entry(line + "length").setDouble(Math.min(0.95, Math.abs(speed) / 150));
  }

  // The GLB nodes retain their absolute robot coordinates. Translate by p-Rp
  // so a rotation around the Y axle leaves its center p fixed.
  private static Pose3d shaft(double x, double z, double radians) {
    var pivot = new Translation3d(x, 0, z);
    var rotation = new Rotation3d(0, radians, 0);
    return new Pose3d(pivot.minus(pivot.rotateBy(rotation)), rotation);
  }

  static Pose3d[] components(Snapshot s) {
    double left = s.drive().leftMeters() / .0762, right = s.drive().rightMeters() / .0762;
    // Slow the visual shafts to avoid apparent reversal at 30 fps.
    double shared = s.rollerAngle() / 8, feeder = s.feederAngle() / 8;
    return new Pose3d[] {
      shaft(-.2233, .0764, left), shaft(-.0008, .0746, left), shaft(.2218, .0764, left),
      shaft(-.2233, .0764, right), shaft(-.0008, .0746, right), shaft(.2218, .0764, right),
      shaft(.1335, .4266, shared), shaft(.0961, .309, feeder),
      shaft(.2493, .2265, -shared), shaft(.2945, .1635, -shared)
    };
  }

  void publish(Snapshot s) {
    var d = s.drive();
    robot.set(new Pose3d(d.x(), d.y(), s.terrain().height(),
        new Rotation3d(0, s.terrain().pitch(), d.yaw())));
    components.set(components(s));
    long held = s.pieces().stream().filter(p -> p.phase() == Phase.HELD).count();
    score.set(new long[]{s.score().positiveX(), s.score().negativeX(), held,
        Session.HOPPER_CAPACITY, s.pieces().size(), s.enabled() ? 1 : 0});
    fuel.set(s.pieces().stream().map(p -> new Pose3d(p.x(), p.y(), p.z(), new Rotation3d()))
        .toArray(Pose3d[]::new));
    entry("seconds").setDouble(s.seconds());
    entry("enabled").setBoolean(s.enabled());
    entry("leftMeters").setDouble(d.leftMeters());
    entry("rightMeters").setDouble(d.rightMeters());
    entry("yawRadians").setDouble(d.yaw());
    entry("transfer").setString(s.transfer().name());
    entry("pieces").setStringArray(s.pieces().stream().map(p -> p.phase().name()).toArray(String[]::new));
    entry("faults").setStringArray(s.faults().entrySet().stream()
        .map(f -> f.getKey() + "@" + f.getValue() + "s").toArray(String[]::new));
    s.motors().forEach((role, output) -> {
      entry(role + "/requestedVolts").setDouble(output.requestedVolts());
      entry(role + "/appliedVolts").setDouble(output.appliedVolts());
    });
    speed("Shared", s.rollerRadSec());
    speed("Feeder", s.feederRadSec());
    nt.flush();
  }

  @Override public void close() {
    robot.close();
    fuel.close();
    components.close();
    score.close();
    entries.values().forEach(NetworkTableEntry::unpublish);
  }
}
