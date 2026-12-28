package org.chargingcourses.ccmsim;

import static org.chargingcourses.ccmsim.Drive.*;
import java.util.*;
import java.util.function.*;

/** One robot, one simulation thread. No scheduler, network or hardware ownership. */
public final class Session implements AutoCloseable {
  public enum Role { LEFT, RIGHT, ROLLER, FEEDER }
  public enum Unit { DUTY, VOLTS }
  public enum Fault { REVERSE_RIGHT, MISSING_FEEDER, JAM, DROP_SPEED, FREEZE_LEFT, DISCONNECT }
  public enum Phase { LOOSE, HELD, LAUNCHED, EJECTED, CAPTURED, SCORED }
  public record Score(int positiveX, int negativeX) {}
  public record Terrain(double height, double pitch) {}
  public enum Transfer { IDLE, PICKUP, STORED, PREPARING, READY, TOO_SLOW, JAMMED,
                         DISABLED, FEEDING, RELEASE, EJECT, NO_FEEDER }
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
      if (finite("release height", exitHeight) <= Field.R)
        throw new IllegalArgumentException("release: set height above Fuel center");
      positive("launch speed", launchMps);
      positive("vertical speed", verticalMps);
      positive("roller gain", rollerRadPerSecPerVolt);
      positive("roller time constant", spinSeconds);
      positive("launch threshold", readyRadPerSec);
    }

    public static Profile demo() {
      return new Profile(new Drive.Config(0.6, 0.35, 0.15), new Point(0, 0), 0,
          List.of(new Point(1, 0), new Point(1, 1), new Point(1, -1),
              new Point(-1, 0), new Point(-1, 1), new Point(-1, -1),
              new Point(0, 1.5), new Point(.18, 1.5), new Point(.09, 1.66),
              new Point(0, -1.5), new Point(-.18, -1.5), new Point(-.09, -1.66)), false,
          0.45, 0.20, 0.25, 0.5, 2.6, 6.2, 10, 0.2, 90);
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
                         List<Piece> pieces, Transfer transfer, Map<Fault, Double> faults,
                         Score score, Terrain terrain, double rollerAngle, double feederAngle) {}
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

  private Field field;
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
    field = new Field(profile, drive);
    var neutral = new EnumMap<Role, Effort>(Role.class);
    for (var r : Role.values()) neutral.put(r, new Effort(0, 0));
    return new Snapshot(0, 0, false, Map.copyOf(neutral), drive, 0, 0, field.pieces(),
                        Transfer.DISABLED, Map.of(), field.score(), Field.terrain(drive), 0, 0);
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

  /** Place additional practice Fuel. The next tick publishes the new pieces. */
  public int addFuel(int count) {
    check();
    if (enabled.getAsBoolean()) throw new IllegalStateException("addFuel: disable the robot first");
    if (count < 0) throw new IllegalArgumentException("addFuel: count must be nonnegative");
    return field.addFuel(last.drive, count);
  }

  public static final int HOPPER_CAPACITY = Field.CAPACITY, MAX_FUEL = Field.MAX_FUEL;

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
      int count = (int) Math.ceil(dt / .005);
      double h = dt / count;
      State drive = last.drive;
      double spin = -Math.expm1(-h / profile.spinSeconds);
      double rollerV = inputs.get(Role.ROLLER).appliedVolts;
      double feederV = inputs.get(Role.FEEDER).appliedVolts;
      double roller = last.rollerRadSec, feeder = last.feederRadSec;
      double rollerAngle = last.rollerAngle, feederAngle = last.feederAngle;
      Transfer result = Transfer.IDLE;
      for (int i = 0; i < count; ++i) {
        drive = Field.drive(profile.drive, drive, inputs.get(Role.LEFT).appliedVolts,
                            inputs.get(Role.RIGHT).appliedVolts, h);
        double dr = (rollerV * profile.rollerRadPerSecPerVolt - roller) * spin;
        double df = (feederV * profile.rollerRadPerSecPerVolt - feeder) * spin;
        rollerAngle += (roller + dr / 2) * h;
        feederAngle += (feeder + df / 2) * h;
        roller += dr;
        feeder += df;
        var event = field.step(drive, h, on, faults.containsKey(Fault.JAM),
            faults.containsKey(Fault.MISSING_FEEDER), rollerV, feederV, roller, feeder);
        if (result != Transfer.RELEASE && result != Transfer.EJECT) result = event;
      }
      commit(new Snapshot(tick, last.seconds + dt, on, inputs, drive, roller, feeder,
                          field.pieces(), result, Map.copyOf(faults), field.score(),
                          Field.terrain(drive), rollerAngle, feederAngle));
      return last;
    } finally {
      updating = false;
    }
  }

  @Override public void close() {
    if (closed) return;
    check();
    closed = true;
  }
}
