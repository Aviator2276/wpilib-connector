package frc.robot;

import org.wpilib.driverstation.DriverStation;
import org.wpilib.framework.RobotBase;
import org.wpilib.framework.TimedRobot;
import org.wpilib.hardware.discrete.PWM;
import org.wpilib.hardware.imu.OnboardIMU;
import org.wpilib.hardware.rotation.QuadratureEncoder;
import org.wpilib.networktables.NetworkTableInstance;
import org.wpilib.system.RobotController;

/** Desktop teaching fixture, not a deployable robot configuration. */
public final class Robot extends TimedRobot {
  public static void main(String[] args) {
    RobotBase.startRobot(Robot::new);
  }

  private final Devices devices;
  private Bindings bindings;
  private Viewer viewer;
  private int autoTick;
  private boolean resetHeld, addHeld, fillHeld;

  public Robot() {
    if (!isSimulation()) throw new IllegalStateException("Use this demo in desktop simulation only");
    devices = new Devices();
  }

  static final class Devices implements AutoCloseable {
    final PWM left = new PWM(0), right = new PWM(1), roller = new PWM(2), feeder = new PWM(3);
    final QuadratureEncoder leftWheel = new QuadratureEncoder(4, 5);
    final QuadratureEncoder rightWheel = new QuadratureEncoder(6, 7);
    final OnboardIMU imu = new OnboardIMU(OnboardIMU.MountOrientation.FLAT);

    Devices() {
      leftWheel.setDistancePerPulse(Math.PI * 0.1524 / 4096);
      rightWheel.setDistancePerPulse(Math.PI * 0.1524 / 4096);
    }

    static void set(PWM motor, double duty) {
      motor.setPulseTimeMicroseconds(1500 + (int) Math.round(500 * Math.clamp(duty, -1, 1)));
    }

    void command(double forward, double clockwise, boolean intake, boolean spin,
                 boolean feed, boolean eject) {
      set(left, forward + clockwise);
      set(right, forward - clockwise);
      set(roller, spin ? 1 : intake ? -0.65 : 0);
      set(feeder, eject ? -1 : feed ? 1 : 0);
    }

    @Override public void close() {
      left.close();
      right.close();
      roller.close();
      feeder.close();
      leftWheel.close();
      rightWheel.close();
    }
  }

  @Override public void simulationStart() {
    bindings = Bindings.open(isSimulation(), devices, RobotBase::isEnabled,
                             RobotController::getBatteryVoltage);
    viewer = new Viewer(NetworkTableInstance.getDefault(), "/Practice", "/ccmsim");
  }

  @Override public void teleopPeriodic() {
    var pad = DriverStation.getGenericHID(0);
    // The 2027 beta backend masks 1L << button, starting at zero.
    devices.command(-pad.getRawAxis(1), pad.getRawAxis(0), pad.getRawButton(0),
        pad.getRawButton(1), pad.getRawButton(2), pad.getRawButton(3));
  }

  @Override public void autonomousStart() { autoTick = 0; }

  @Override public void autonomousPeriodic() {
    devices.command(autoTick < 50 ? 0.3 : 0, 0, autoTick < 50,
                    autoTick >= 50 && autoTick < 110, autoTick >= 90 && autoTick < 110, false);
    autoTick++;
  }

  @Override public void disabledStart() {
    devices.command(0, 0, false, false, false, false);
    // A mechanism button held across Disable must not change the field.
    var pad = DriverStation.getGenericHID(0);
    addHeld = pad.getRawButton(0);
    fillHeld = pad.getRawButton(1);
    resetHeld = pad.getRawButton(2) && pad.getRawButton(3);
  }

  @Override public void disabledPeriodic() {
    var pad = DriverStation.getGenericHID(0);
    boolean reset = pad.getRawButton(2) && pad.getRawButton(3);
    boolean add = pad.getRawButton(0), fill = pad.getRawButton(1);
    if (bindings != null) {
      if (reset && !resetHeld) bindings.sim.reset();
      else if (!reset && fill && !fillHeld) bindings.sim.addFuel(org.chargingcourses.ccmsim.Session.MAX_FUEL);
      else if (!reset && add && !addHeld) bindings.sim.addFuel(12);
    }
    addHeld = add;
    fillHeld = fill;
    resetHeld = reset;
  }

  @Override public void simulationPeriodic() {
    var s = bindings.sim.step(bindings.sim.snapshot().tick() + 1, 0.02);
    viewer.publish(s);
  }

  @Override public void close() {
    if (viewer != null) viewer.close();
    if (bindings != null) bindings.close();
    devices.close();
    super.close();
  }
}
