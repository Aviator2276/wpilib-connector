package frc.robot;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.chargingcourses.ccmsim.Session.*;
import org.junit.jupiter.api.*;
import org.wpilib.hardware.discrete.DigitalInput;
import org.wpilib.hardware.hal.HAL;
import org.wpilib.networktables.NetworkTableInstance;
import org.wpilib.simulation.DIOSim;

class BindingsTest {
  @BeforeAll static void init() { HAL.initialize(); }

  @Test void noRealModeAccess() {
    assertThrows(IllegalStateException.class, () -> Bindings.open(false, null, null, null));
  }

  @Test void sameCommandsDifferentDevice() {
    for (boolean broken : new boolean[]{false, true}) {
      try (var d = new Robot.Devices(); var bindings = Bindings.open(true, d, () -> true, () -> 12)) {
        for (int i = 0; i < 100; i++) {
          d.command(i < 50 ? 0.3 : 0, 0, i < 50, i >= 50, i >= 90, false);
          if (broken) d.feeder.setDisabled();
          bindings.sim.step(i + 1, 0.02);
        }
        var s = bindings.sim.snapshot();
        assertEquals(broken ? Phase.HELD : Phase.LAUNCHED, s.pieces().getFirst().phase());
        assertEquals(broken ? 0 : 12, s.motors().get(Role.FEEDER).appliedVolts());
        System.out.println("feed=true broken=" + broken + " " + s.pieces().getFirst());
      }
    }
  }

  @Test void sensorsAndReset() {
    boolean[] enabled = {true};
    try (var d = new Robot.Devices(); var bindings = Bindings.open(true, d, () -> enabled[0], () -> 12)) {
      d.command(0.3, -0.1, false, false, false, false);
      var sim = bindings.sim;
      for (int i = 1; i <= 20; i++) sim.step(i, 0.02);
      var state = sim.snapshot().drive();
      assertTrue(state.yaw() > 0);
      assertEquals(state.yaw(), d.imu.getYawRadians(), 1e-5);
      assertEquals(state.leftMeters(), d.leftWheel.getDistance(), 0.0002);
      assertEquals(state.rightMps(), d.rightWheel.getRate(), 0.001);
      d.leftWheel.reset();
      d.imu.resetYaw();
      var next = sim.step(21, 0.02).drive();
      assertTrue(next.x() > state.x());
      assertEquals(next.leftMeters() - state.leftMeters(), d.leftWheel.getDistance(), 0.0002);
      assertEquals(next.yaw() - state.yaw(), d.imu.getYawRadians(), 1e-5);
      enabled[0] = false;
      sim.reset();
      assertEquals(0, d.leftWheel.getDistance());
      assertEquals(0, d.imu.getYawRadians(), 1e-5);
    }
  }

  @Test void syntheticSwitch() {
    try (var input = new DigitalInput(8)) {
      var wire = new DIOSim(input);
      boolean activeLow = true;
      var signal = new java.util.concurrent.atomic.AtomicReference<Optional<Boolean>>();
      var feedback = new Feedback("DIO:local:8", s -> {
        boolean pressed = s.drive().leftMeters() > 0.1;
        signal.set(s.faults().containsKey(Fault.DISCONNECT) ? Optional.empty() : Optional.of(pressed));
        signal.get().ifPresent(value -> wire.setValue(value != activeLow));
      });
      var motors = new EnumMap<Role, Motor>(Role.class);
      for (var role : Role.values()) motors.put(role, new Motor("demo:local:" + role,
          Unit.VOLTS, 1, () -> role == Role.LEFT || role == Role.RIGHT ? 6 : 0));
      try (var sim = new org.chargingcourses.ccmsim.Session(Profile.demo(), motors,
          () -> true, () -> 12, List.of(feedback))) {
        sim.step(1, 0.02);
        assertTrue(input.get());
        for (int i = 2; i <= 20; i++) sim.step(i, 0.02);
        assertFalse(input.get());
        sim.fault(Fault.DISCONNECT, true);
        sim.step(21, 0.02);
        assertTrue(signal.get().isEmpty());
      }
    }
  }

  @Test void viewerLifetime() {
    try (var nt = NetworkTableInstance.create(); var d = new Robot.Devices();
         var b = Bindings.open(true, d, () -> true, () -> 12)) {
      for (int i = 1; i <= 2; i++) {
        try (var v = new Viewer(nt, "/Demo", "/Test")) {
          v.publish(b.sim.step(i, 0.02));
          assertThrows(IllegalStateException.class, () -> new Viewer(nt, "/Demo", "/Test"));
        }
      }
    }
  }
}
