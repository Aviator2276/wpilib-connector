import java.util.*;
import org.chargingcourses.ccmsim.*;
import org.chargingcourses.ccmsim.Session.*;
import static org.chargingcourses.ccmsim.Session.Role.*;

/** Plain Java, including the intentionally broken student-output trace. */
public class ModelTest {
  boolean enabled = true;
  double left, right, roller, feeder;
  Measurement sensor;
  final Map<Role, Motor> outputs = new EnumMap<>(Map.of(
      LEFT, new Motor("demo:pwm:0", Unit.DUTY, 1, () -> left),
      RIGHT, new Motor("demo:pwm:1", Unit.DUTY, -1, () -> -right),
      ROLLER, new Motor("demo:pwm:2", Unit.VOLTS, 1, () -> roller),
      FEEDER, new Motor("demo:pwm:3", Unit.VOLTS, 1, () -> feeder)));
  final Feedback encoder = new Feedback("demo:dio:4",
      s -> sensor = new Measurement(s.drive().leftMeters(), s.drive().leftMps()));
  Session create() {
    Session s = new Session(Profile.demo(), outputs, () -> enabled, () -> 12, List.of(encoder));
    s.freezeTarget(encoder.channel());
    return s;
  }
  final Session sim = create();

  static void rejects(Runnable task) {
    try { task.run(); throw new AssertionError("expected rejection"); }
    catch (IllegalArgumentException | IllegalStateException expected) { }
  }

  Snapshot run(int n) {
    while (n-- > 0) {
      Snapshot s = sim.step(sim.snapshot().tick() + 1, 0.02);
      assert s.pieces().size() == 12;
    }
    return sim.snapshot();
  }

  void reset() {
    enabled = false;
    left = right = roller = feeder = 0;
    sim.reset();
    assert sensor.meters() == 0 && sim.snapshot().faults().isEmpty();
    enabled = true;
  }

  void load() {
    reset();
    left = right = 0.3;
    roller = -8;
    var held = run(50);
    assert held.pieces().getFirst().phase() == Phase.HELD;
    assert held.drive().x() > 1 && held.drive().yaw() == 0;
    left = right = 0;
    roller = 15;
    var ready = run(40);
    assert ready.transfer() == Transfer.READY;
    assert ready.motors().get(ROLLER).appliedVolts() == 12;
  }

  Snapshot trace(boolean broken) {
    load();
    // The same feed button is held in both runs. Only the output assignment differs.
    feeder = broken ? 0 : 12;
    var s = run(10);
    var piece = s.pieces().getFirst();
    System.out.printf(Locale.ROOT, "feed=true broken=%s tick=%d feeder=%.1fV roller=%.2frad/s %s x=%.3fm z=%.3fm%n",
        broken, s.tick(), s.motors().get(FEEDER).appliedVolts(), s.rollerRadSec(),
        piece.phase(), piece.x(), piece.z());
    assert piece.phase() == (broken ? Phase.HELD : Phase.LAUNCHED);
    var settled = run(160);
    assert settled.pieces().getFirst().phase() == (broken ? Phase.HELD : Phase.LOOSE);
    assert settled.score().positiveX() == (broken ? 0 : 1) : settled;
    return s;
  }

  void test() {
    assert ModelTest.class.desiredAssertionStatus();
    var pass = trace(false);
    trace(true);
    assert pass.equals(trace(false));
    reset();
    roller = -12;
    assert run(50).pieces().stream().allMatch(p -> p.phase() == Phase.LOOSE);
    // Start with an empty world and verify that a switch or roller cannot create Fuel.
    var p = Profile.demo();
    var empty = new Profile(p.drive(), p.start(), p.yaw(), List.of(), false,
        p.intakeOffset(), p.radius(), p.exitOffset(), p.exitHeight(), p.launchMps(),
        p.verticalMps(), p.rollerRadPerSecPerVolt(), p.spinSeconds(), p.readyRadPerSec());
    try (var stateless = new Session(empty, outputs, () -> true, () -> 12, List.of())) {
      assert stateless.step(1, 0.02).pieces().isEmpty();
    }
    rejects(() -> new Session(p, outputs, () -> true, () -> 12, List.of(encoder, encoder)));
    rejects(() -> new Session(p, outputs, () -> true, () -> 12, List.of(
        new Feedback(outputs.get(LEFT).channel(), s -> {}))));
    reset();
    left = right = 0.3;
    roller = -8;
    run(30);
    roller = 12;
    run(35);
    feeder = 12;
    Snapshot moving = run(6);
    assert moving.pieces().getFirst().phase() == Phase.LAUNCHED;
    assert moving.pieces().getFirst().vx() > p.launchMps();
    enabled = false;
    double previousX = moving.drive().x();
    assert run(1).drive().x() > previousX;
    assert sim.snapshot().pieces().getFirst().phase() == Phase.LAUNCHED;
    reset();
    assert sim.snapshot().pieces().getFirst().x() == 1;
    for (var fault : List.of(Fault.MISSING_FEEDER, Fault.JAM, Fault.DROP_SPEED)) {
      load();
      sim.fault(fault, true);
      double at = sim.snapshot().seconds();
      run(20);
      feeder = 12;
      var s = run(30);
      assert s.pieces().getFirst().phase() == Phase.HELD;
      assert s.faults().get(fault) == at;
      System.out.println(fault + " at " + at + "s: " + s.transfer());
    }
    load();
    feeder = 0.1;
    run(1);
    feeder = 0;
    assert run(5).transfer() == Transfer.READY;
    enabled = false;
    feeder = 12;
    var off = run(1);
    assert off.rollerRadSec() > 0 && off.rollerRadSec() < 120;
    assert off.motors().get(FEEDER).requestedVolts() == 12;
    assert off.motors().get(FEEDER).appliedVolts() == 0;
    assert run(10).pieces().getFirst().phase() == Phase.HELD;
    enabled = true;
    feeder = -12;
    assert run(7).pieces().getFirst().phase() == Phase.EJECTED;
    reset();
    left = right = -0.5;
    assert run(20).drive().x() < 0;
    reset();
    right = 0.4;
    left = -right;
    var pivot = run(10).drive();
    assert pivot.yaw() > 0 && pivot.x() == 0;
    sim.fault(Fault.FREEZE_LEFT, true);
    var frozen = sensor;
    assert run(10).drive().leftMeters() != frozen.meters() && sensor == frozen;
    reset();
    sim.fault(Fault.REVERSE_RIGHT, true);
    left = right = 0.4;
    assert run(10).drive().yaw() < 0;
    rejects(sim::reset);
    rejects(() -> sim.addFuel(12));
    rejects(() -> sim.step(10, 0.02));
    rejects(() -> sim.step(11, Double.NaN));
    rejects(() -> sim.step(11, 20));
    rejects(() -> new Drive.Config(-1, 1, 1));
    left = 12;
    rejects(() -> run(1));
    left = Double.NaN;
    rejects(() -> run(1));
    outputs.put(RIGHT, outputs.get(LEFT));
    rejects(this::create);
    outputs.remove(RIGHT);
    outputs.remove(FEEDER);
    rejects(this::create);
    sim.close();
    sim.close();
    rejects(() -> run(1));
  }

  public static void main(String[] args) {
    if (!ModelTest.class.desiredAssertionStatus()) throw new AssertionError("run with -ea");
    new ModelTest().test();
    new ModelTest().test();
  }
}
