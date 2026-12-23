package frc.robot;

import java.util.*;
import java.util.function.*;
import org.chargingcourses.ccmsim.Session;
import org.chargingcourses.ccmsim.Session.*;
import org.wpilib.hardware.discrete.PWM;
import org.wpilib.hardware.rotation.QuadratureEncoder;
import org.wpilib.simulation.*;

/** Project-owned wiring. Borrow the robot's handles. Never allocate a second controller. */
final class Bindings implements AutoCloseable {
  final Session sim;

  static Bindings open(boolean simulation, Robot.Devices d, BooleanSupplier enabled,
                       DoubleSupplier supply) {
    if (!simulation) throw new IllegalStateException("ccmsim: open only in simulationStart");
    return new Bindings(d, enabled, supply);
  }

  private static Motor motor(PWM pwm) {
    var output = new PWMSim(pwm);
    return new Motor("PWM:local:" + pwm.getChannel(), Unit.DUTY, 1, () -> {
      if (!output.getInitialized()) throw new IllegalStateException("PWM: check channel " + pwm.getChannel());
      int pulse = output.getPulseMicrosecond();
      return pulse == 0 ? 0 : (pulse - 1500) / 500.0;
    });
  }

  private static final class Wheel {
    final QuadratureEncoderSim handle;
    double offset, previous;
    Wheel(QuadratureEncoder encoder) { handle = new QuadratureEncoderSim(encoder); }
    void write(boolean reset, double meters, double mps) {
      if (reset) offset = 0;
      else if (handle.getReset()) offset = previous;
      handle.setReset(false);
      handle.setDistance(meters - offset);
      handle.setRate(mps);
      previous = meters;
    }
  }

  private Bindings(Robot.Devices d, BooleanSupplier enabled, DoubleSupplier supply) {
    Wheel left = new Wheel(d.leftWheel), right = new Wheel(d.rightWheel);
    sim = new Session(Profile.demo(), Map.of(
        Role.LEFT, motor(d.left), Role.RIGHT, motor(d.right),
        Role.ROLLER, motor(d.roller), Role.FEEDER, motor(d.feeder)), enabled, supply, List.of(
        new Feedback("DIO:local:4-5", s -> left.write(s.tick() == 0, s.drive().leftMeters(), s.drive().leftMps())),
        new Feedback("DIO:local:6-7", s -> right.write(s.tick() == 0, s.drive().rightMeters(), s.drive().rightMps())),
        new Feedback("IMU:local:yaw", s -> {
          OnboardIMUSim.setYaw(s.drive().yaw());
          if (s.tick() == 0) d.imu.resetYaw();
        })));
    sim.freezeTarget("DIO:local:4-5");
  }

  @Override public void close() { sim.close(); }
}
