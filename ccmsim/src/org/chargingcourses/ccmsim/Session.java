package org.chargingcourses.ccmsim;

import static org.chargingcourses.ccmsim.Drive.*;
import java.util.*;
import java.util.function.*;

/** One robot, one simulation thread. No scheduler, network or hardware ownership. */
public final class Session implements AutoCloseable {
  public enum Role { LEFT, RIGHT, ROLLER, FEEDER }
  public enum Unit { DUTY, VOLTS }
  public enum Fault { REVERSE_RIGHT, MISSING_FEEDER, JAM, DROP_SPEED, FREEZE_LEFT, DISCONNECT }
  public enum Phase { LOOSE, HELD, LAUNCHED, EJECTED }
  public enum Transfer { IDLE, PICKUP, STORED, PREPARING, READY, TOO_SLOW, JAMMED,
                         DISABLED, RELEASE, EJECT, NO_FEEDER }
  public record Point(double x, double y) {
    public Point { finite("field x", x); finite("field y", y); }
  }
  public record Piece(Phase phase, double x, double y, double z, double vx, double vy, double vz) {}
  public record Profile(Drive.Config drive, Point start, double yaw, List<Point> loose,
                        boolean preload, double intakeOffset, double radius, double exitOffset,
                        double exitHeight, double launchMps, double verticalMps,
                        double rollerRadPerSecPerVolt, double spinSeconds, double readyRadPerSec) {
    public Profile {
      Objects.requireNonNull(drive, "drive: supply geometry");
      Objects.requireNonNull(start, "start: supply a position");
      loose = List.copyOf(loose);
      finite("start yaw", yaw);
      positive("intake offset", intakeOffset);
      positive("pickup radius", radius);
      positive("release offset", exitOffset);
      if (finite("release height", exitHeight) <= FLOOR)
        throw new IllegalArgumentException("release: set height above Fuel center");
      positive("launch speed", launchMps);
      positive("vertical speed", verticalMps);
      positive("roller gain", rollerRadPerSecPerVolt);
      positive("roller time constant", spinSeconds);
      positive("launch threshold", readyRadPerSec);
    }

    public static Profile demo() {
      return new Profile(new Drive.Config(0.6, 0.35, 0.15), new Point(0, 0), 0,
          List.of(new Point(1, 0), new Point(1, 1), new Point(1, -1)), false,
          0.45, 0.28, 0.25, 0.5, 3, 5, 10, 0.2, 90);
    }
  }

  /** Physical identity is family:bus:port. Sign converts electrical to mechanism direction. */
  public record Motor(String channel, Unit unit, int sign, DoubleSupplier read) {
    public Motor {
      validateChannel("motor", channel);
      if (unit == null || read == null || Math.abs(sign) != 1)
        throw new IllegalArgumentException(channel + ": supply DUTY or VOLTS, sign +/-1 and reader");
    }
  }
  public record Effort(double requestedVolts, double appliedVolts) {}
  public record Measurement(double meters, double mps) {}
  public record Snapshot(long tick, double seconds, boolean enabled, Map<Role, Effort> motors,
                         State drive, double rollerRadSec, double feederRadSec,
                         List<Piece> pieces, Transfer transfer, Map<Fault, Double> faults) {}
  public record Feedback(String channel, Consumer<Snapshot> writer) {
    public Feedback {
      validateChannel("feedback", channel);
      Objects.requireNonNull(writer, channel + ": provide a feedback writer");
    }
  }

  private static void validateChannel(String role, String id) {
    if (id == null || !id.matches("[\\w.-]+:[\\w.-]+:[\\w.-]+"))
      throw new IllegalArgumentException(role + ": supply family:bus:port");
  }

  private static final double FLOOR = 0.075;
  private final Thread owner = Thread.currentThread();
  private final Profile profile;
  private final Map<Role, Motor> motors;
  private final List<Feedback> feedback;
  private final BooleanSupplier enabled;
  private final DoubleSupplier battery;
  private final Map<Fault, Double> faults = new EnumMap<>(Fault.class);
  private Snapshot last;
  private boolean closed;
  private boolean updating;

  public Session(Profile profile, Map<Role, Motor> motors, BooleanSupplier enabled,
                 DoubleSupplier battery, List<Feedback> feedback) {
    this.profile = Objects.requireNonNull(profile, "profile: supply physical parameters");
    this.enabled = Objects.requireNonNull(enabled, "enable: bind the driver station");
    this.battery = Objects.requireNonNull(battery, "supply: bind measured volts");
    var used = new HashSet<String>();
    for (var role : Role.values()) {
      var m = motors.get(role);
      if (m == null) throw new IllegalArgumentException(role + ": bind an output");
      if (!used.add(m.channel)) throw new IllegalArgumentException(role + ": duplicate " + m.channel);
    }
    for (var f : feedback)
      if (!used.add(f.channel)) throw new IllegalArgumentException("feedback: duplicate " + f.channel);
    this.motors = Map.copyOf(motors);
    this.feedback = List.copyOf(feedback);
    last = initial();
  }

  private Snapshot initial() {
    var drive = new State(profile.start.x, profile.start.y, profile.yaw, 0, 0, 0, 0);
    var pieces = new ArrayList<Piece>();
    for (var p : profile.loose) pieces.add(loose(p.x, p.y));
    if (profile.preload) pieces.add(atExit(drive, Phase.HELD, 0, 0));
    var neutral = new EnumMap<Role, Effort>(Role.class);
    for (var r : Role.values()) neutral.put(r, new Effort(0, 0));
    return new Snapshot(0, 0, false, Map.copyOf(neutral), drive, 0, 0, List.copyOf(pieces),
                        Transfer.DISABLED, Map.of());
  }

  private void check() {
    if (Thread.currentThread() != owner || closed || updating)
      throw new IllegalStateException("session: use the owning thread outside callbacks before close");
  }

  public void fault(Fault fault, boolean active) {
    check();
    if (active && fault == Fault.FREEZE_LEFT && leftChannel == null)
      throw new IllegalStateException("FREEZE_LEFT: select a feedback writer with freezeTarget first");
    if (active) faults.putIfAbsent(fault, last.seconds);
    else faults.remove(fault);
  }

  public Snapshot snapshot() { return last; }

  public void reset() {
    check();
    if (enabled.getAsBoolean()) throw new IllegalStateException("reset: disable the robot first");
    faults.clear();
    updating = true;
    try { commit(initial()); } finally { updating = false; }
  }

  private void commit(Snapshot next) {
    last = next;
    for (var f : feedback) {
      if (next.faults.containsKey(Fault.FREEZE_LEFT) && f.channel.equals(leftChannel)) continue;
      f.writer.accept(next);
    }
  }

  private String leftChannel;
  public void freezeTarget(String channel) {
    check();
    if (feedback.stream().noneMatch(f -> f.channel.equals(channel)))
      throw new IllegalArgumentException("freeze: bind the left feedback channel first");
    leftChannel = channel;
  }

  private Map<Role, Effort> sample(boolean on) {
    double supply = finite("supply volts", battery.getAsDouble());
    if (supply < 0) throw new IllegalArgumentException("supply: use nonnegative volts");
    var inputs = new EnumMap<Role, Effort>(Role.class);
    for (var role : Role.values()) {
      Motor m = motors.get(role);
      double request = finite(role.name(), m.read.getAsDouble());
      if (m.unit == Unit.DUTY) {
        if (Math.abs(request) > 1) throw new IllegalArgumentException(role + ": use duty [-1,1] or VOLTS");
        request *= supply;
      }
      double applied = on ? Math.clamp(request * m.sign, -supply, supply) : 0;
      if (role == Role.RIGHT && faults.containsKey(Fault.REVERSE_RIGHT)) applied *= -1;
      if (role == Role.FEEDER && faults.containsKey(Fault.MISSING_FEEDER)) applied = 0;
      if (role == Role.ROLLER && faults.containsKey(Fault.DROP_SPEED)) applied *= 0.25;
      inputs.put(role, new Effort(request, applied));
    }
    return Map.copyOf(inputs);
  }

  public Snapshot step(long tick, double dt) {
    check();
    if (tick != last.tick + 1) throw new IllegalArgumentException("tick: expected " + (last.tick + 1));
    positive("step seconds", dt);
    if (dt > 0.1) throw new IllegalArgumentException("step: use seconds, at most 0.1");
    updating = true;
    try {
      boolean on = enabled.getAsBoolean();
      var inputs = sample(on);
      State drive = advance(profile.drive, last.drive, inputs.get(Role.LEFT).appliedVolts,
                            inputs.get(Role.RIGHT).appliedVolts, dt);
      double spin = -Math.expm1(-dt / profile.spinSeconds);
      double rollerV = inputs.get(Role.ROLLER).appliedVolts;
      double feederV = inputs.get(Role.FEEDER).appliedVolts;
      double roller = last.rollerRadSec + (rollerV * profile.rollerRadPerSecPerVolt - last.rollerRadSec) * spin;
      double feeder = last.feederRadSec + (feederV * profile.rollerRadPerSecPerVolt - last.feederRadSec) * spin;
      var pieces = new ArrayList<>(last.pieces);
      Transfer result = move(pieces, drive, dt, on, rollerV, feederV, roller, feeder);
      commit(new Snapshot(tick, last.seconds + dt, on, inputs, drive, roller, feeder,
                          List.copyOf(pieces), result, Map.copyOf(faults)));
      return last;
    } finally {
      updating = false;
    }
  }

  private static Piece loose(double x, double y) {
    return new Piece(Phase.LOOSE, x, y, FLOOR, 0, 0, 0);
  }

  private Piece atExit(State d, Phase phase, double horizontal, double vertical) {
    double c = Math.cos(d.yaw()), s = Math.sin(d.yaw());
    double v = (d.leftMps() + d.rightMps()) / 2 + horizontal;
    double tangent = profile.exitOffset * (d.rightMps() - d.leftMps()) / profile.drive.trackMeters();
    return new Piece(phase, d.x() + profile.exitOffset * c, d.y() + profile.exitOffset * s,
        profile.exitHeight, v * c - tangent * s, v * s + tangent * c, vertical);
  }

  private Transfer move(List<Piece> pieces, State d, double dt, boolean on,
                        double rollerV, double feederV, double roller, double feeder) {
    int held = -1;
    for (int i = 0; i < pieces.size(); i++) {
      var p = pieces.get(i);
      if (p.phase == Phase.HELD) {
        held = i;
        pieces.set(i, atExit(d, Phase.HELD, 0, 0));
      } else if (p.phase != Phase.LOOSE) {
        double z = p.z + dt * (p.vz - 4.905 * dt);
        double x = p.x + dt * p.vx, y = p.y + dt * p.vy;
        pieces.set(i, z <= FLOOR ? loose(x, y)
            : new Piece(p.phase, x, y, z, p.vx, p.vy, p.vz - 9.81 * dt));
      }
    }
    if (!on) return Transfer.DISABLED;
    if (faults.containsKey(Fault.JAM)) return Transfer.JAMMED;
    if (held < 0) {
      if (rollerV < 0 && roller < -10 && feederV == 0) {
        double x = d.x() + profile.intakeOffset * Math.cos(d.yaw());
        double y = d.y() + profile.intakeOffset * Math.sin(d.yaw());
        for (int i = 0; i < pieces.size(); i++) {
          var p = pieces.get(i);
          if (p.phase == Phase.LOOSE && Math.hypot(p.x - x, p.y - y) <= profile.radius) {
            pieces.set(i, atExit(d, Phase.HELD, 0, 0));
            return Transfer.PICKUP;
          }
        }
      }
      return Transfer.IDLE;
    }
    if (feederV < 0 && feeder < -10) {
      pieces.set(held, atExit(d, Phase.EJECTED, 1, 0));
      return Transfer.EJECT;
    }
    if (rollerV <= 0) return feederV > 0 ? Transfer.TOO_SLOW : Transfer.STORED;
    if (roller < profile.readyRadPerSec) return feederV > 0 ? Transfer.TOO_SLOW : Transfer.PREPARING;
    if (feederV <= 0) return faults.containsKey(Fault.MISSING_FEEDER) ? Transfer.NO_FEEDER : Transfer.READY;
    if (feeder < 10) return Transfer.PREPARING;
    pieces.set(held, atExit(d, Phase.LAUNCHED, profile.launchMps, profile.verticalMps));
    return Transfer.RELEASE;
  }

  @Override public void close() {
    if (closed) return;
    check();
    closed = true;
  }
}
