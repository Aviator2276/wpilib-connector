package org.chargingcourses.ccmsim;

import static org.chargingcourses.ccmsim.Session.*;
import java.util.List;

/** Deterministic geometry, trajectory and contact checks in meters. */
public final class FieldTest {
  static final Profile demo = Profile.demo();

  static Drive.State at(double x, double y, double yaw, double speed) {
    return new Drive.State(x, y, yaw, 0, 0, speed, speed);
  }

  static Field world(Drive.State state, boolean preload, Point... fuel) {
    return new Field(new Profile(demo.drive(), new Point(state.x(), state.y()), state.yaw(),
        List.of(fuel), preload, demo.intakeOffset(), demo.radius(), demo.exitOffset(),
        demo.exitHeight(), demo.launchMps(), demo.verticalMps(),
        demo.rollerRadPerSecPerVolt(), demo.spinSeconds(), demo.readyRadPerSec()), state);
  }

  static void bounds() {
    for (int sign : new int[]{-1, 1}) {
      var d = at(0, 0, sign > 0 ? 0 : Math.PI, 0);
      for (int i = 0; i < 300; ++i) d = Field.drive(demo.drive(), d, 12, 12, .005);
      assert Math.abs(d.x() * sign - (Field.HUB - .597 - Field.LENGTH)) < .01 : d;
      assert Math.abs(d.leftMps()) < .1;
      assert !Field.clear(sign * 7.4, 0, 0);
      assert !Field.clear(sign * Field.HUB, 2.6, 0);
      assert Field.clear(sign * Field.HUB, 3.35, 0);
      assert !Field.clear(0, sign * (Field.Y - .42), Math.PI / 4);
      assert Field.clear(0, sign * (Field.Y - .42), 0);
      assert !Field.clear(sign * (Field.X - .3), 2, 0);
      assert Field.terrain(at(sign * Field.HUB, 1.5, 0, 0)).height() > .16;
      assert Field.terrain(at(sign * Field.HUB - .3, 1.5, 0, 0)).pitch() < 0;
    }
  }

  static void shot(int sign, double offset, boolean expectScore) {
    var d = at(sign * 1.26, offset, sign > 0 ? 0 : Math.PI, 0);
    var f = world(d, true);
    boolean sawCapture = false, sawReturn = false, sawBounce = false;
    double prev = 0;
    for (int i = 0; i < 1400; i++) {
      f.step(d, .005, i < 20, false, false, 12, 12, 118, 100);
      var piece = f.pieces().getFirst();
      assert piece.z() >= Field.R && Math.abs(piece.x()) <= Field.X - Field.R + 1e-8;
      sawCapture |= piece.phase() == Phase.CAPTURED;
      sawReturn |= piece.phase() == Phase.SCORED;
      sawBounce |= prev < -1 && piece.vz() > .5;
      prev = piece.vz();
    }
    assert sawCapture == expectScore && sawReturn == expectScore;
    assert f.score().positiveX() == (sign > 0 && expectScore ? 1 : 0);
    assert f.score().negativeX() == (sign < 0 && expectScore ? 1 : 0);
    if (!expectScore) assert sawBounce;
    assert f.pieces().getFirst().phase() == Phase.LOOSE;
  }

  static void contacts() {
    var d = at(0, 0, 0, 1);
    var f = world(d, false, new Point(.49, 0), new Point(.67, 0));
    for (int i = 0; i < 50; ++i) {
      f.step(at(i * .005, 0, 0, 1), .005, true, false, false, 0, 0, 0, 0);
    }
    var pieces = f.pieces();
    assert pieces.get(1).vx() > 0;
    assert pieces.get(1).x() - pieces.get(0).x() > .149;
    assert pieces.stream().allMatch(p -> p.phase() == Phase.LOOSE);

    d = at(Field.X - 1, 1.5, 0, 0);
    f = world(d, true);
    boolean bounce = false;
    for (int i = 0; i < 240; ++i) {
      f.step(d, .005, true, false, false, 0, -12, 0, -120);
      var p = f.pieces().getFirst();
      assert p.x() <= Field.X - Field.R + 1e-8;
      bounce |= p.vx() < -.1;
    }
    assert bounce;
    assert f.score().positiveX() == 0;
  }

  static void intake() {
    var d = at(0, 0, 0, 0);
    var f = world(d, false, new Point(.51, 0), new Point(.5, .17));
    var prev = f.pieces().getFirst();
    for (int i = 0; i < 70; i++) {
      f.step(d, .005, true, false, false, -8, 0, -80, 0);
      var p = f.pieces().getFirst();
      assert Math.abs(p.x() - prev.x()) < .02 && Math.abs(p.z() - prev.z()) < .01;
      prev = p;
    }
    assert f.pieces().stream().filter(p -> p.phase() == Phase.HELD).count() == 2;
    for (int i = 0; i < 3; i++) f.step(d, .005, true, false, false, 12, 12, 120, 100);
    for (int i = 0; i < 60; i++) f.step(d, .005, true, false, false, 12, 0, 120, 0);
    assert f.pieces().getFirst().phase() == Phase.HELD;
    assert Math.abs(f.pieces().getFirst().x() + .055) < 1e-9;
  }

  static void hopper() {
    var d = at(0, 0, 0, 0);
    var f = world(d, false);
    for (int i = 0; i < 7; i++) {
      assert f.addFuel(d, 1) == 1;
      for (int j = 0; j < 55; j++) f.step(d, .005, true, false, false, -12, 0, -120, 0);
    }
    assert f.pieces().stream().filter(p -> p.phase() == Phase.HELD).count() == 6;
    int shots = 0;
    for (int i = 0; i < 400; i++) {
      if (f.step(d, .005, true, false, false, 12, 12, 120, 120) == Transfer.RELEASE) {
        assert f.pieces().get(shots++).phase() == Phase.LAUNCHED;
      }
    }
    assert shots == 6 && f.pieces().size() == 7;
    assert f.addFuel(d, 600) == 593;
    assert f.addFuel(d, 12) == 0;
    for (int i = 0; i < 600; i++) {
      f.step(at(i * .004, 0, 0, .8), .005, true, false, false, -12, 0, -120, 0);
    }
    assert f.pieces().size() == 600;
    assert f.pieces().stream().allMatch(p -> Math.abs(p.x()) < Field.X && Math.abs(p.y()) < Field.Y);
  }

  public static void main(String[] args) {
    hopper();
    bounds();
    contacts();
    intake();
    for (int sign : new int[]{-1, 1}) {
      shot(sign, 0, true);
      shot(sign, 1.5, false);
    }
    System.out.println("Field limits, contact, pickup, feed cancellation, both hubs and misses passed");
  }
}
