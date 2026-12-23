package frc.robot;

import org.wpilib.driverstation.DriverStation;
import org.wpilib.driverstation.GenericHID;
import org.wpilib.framework.RobotBase;
import org.wpilib.framework.TimedRobot;
import org.wpilib.hardware.imu.OnboardIMU;
import org.wpilib.hardware.rotation.QuadratureEncoder;
import org.wpilib.math.geometry.Pose3d;
import org.wpilib.networktables.NetworkTableInstance;
import org.wpilib.networktables.StructArrayPublisher;
import org.wpilib.networktables.StructPublisher;
import org.wpilib.simulation.DifferentialDrivetrainSim;
import org.wpilib.simulation.OnboardIMUSim;
import org.wpilib.simulation.QuadratureEncoderSim;
import org.wpilib.system.RobotController;

/** Simulation-only practice robot. Axis 1 drives, axis 0 turns. */
public final class Robot extends TimedRobot {
  public static void main(String[] args) {
    RobotBase.startRobot(Robot::new);
  }

  private final GenericHID driver = DriverStation.getGenericHID(0);
  private final QuadratureEncoder left = new QuadratureEncoder(0, 1);
  private final QuadratureEncoder right = new QuadratureEncoder(2, 3);
  private final QuadratureEncoderSim leftSim = new QuadratureEncoderSim(left);
  private final QuadratureEncoderSim rightSim = new QuadratureEncoderSim(right);
  private final OnboardIMU imu = new OnboardIMU(OnboardIMU.MountOrientation.FLAT);
  private final DifferentialDrivetrainSim drive = DifferentialDrivetrainSim.createKitbotSim(
      DifferentialDrivetrainSim.KitbotMotor.DUAL_CIM_PER_SIDE,
      DifferentialDrivetrainSim.KitbotGearing.RATIO_10P71,
      DifferentialDrivetrainSim.KitbotWheelSize.SIX_INCH, null);
  private final PracticeField field = new PracticeField();
  private final NetworkTableInstance nt = NetworkTableInstance.getDefault();
  private final StructPublisher<Pose3d> pose =
      nt.getStructTopic("/Practice/Robot", Pose3d.struct).publish();
  private final StructArrayPublisher<Pose3d> fuel =
      nt.getStructArrayTopic("/Practice/Fuel", Pose3d.struct).publish();
  private double forward, turn;
  private boolean collect, shoot;
  private int tick;

  public Robot() {
    left.setDistancePerPulse(Math.PI * 0.1524 / 4096);
    right.setDistancePerPulse(Math.PI * 0.1524 / 4096);
  }

  @Override
  public void teleopPeriodic() {
    forward = -driver.getRawAxis(1);
    turn = driver.getRawAxis(0);
    collect = driver.getRawButton(1);
    shoot = driver.getRawButton(2);
  }

  @Override
  public void autonomousStart() {
    tick = 0;
  }

  @Override
  public void autonomousPeriodic() {
    forward = tick < 50 ? 0.30 : 0;
    turn = 0;
    collect = tick < 50;
    shoot = tick == 70;
    tick++;
  }

  @Override
  public void disabledStart() {
    forward = turn = 0;
    collect = shoot = false;
  }

  @Override
  public void simulationPeriodic() {
    double volts = RobotController.getBatteryVoltage() / Math.max(1, Math.abs(forward) + Math.abs(turn));
    drive.setInputs((forward + turn) * volts, (forward - turn) * volts);
    drive.update(0.02);
    leftSim.setDistance(drive.getLeftPosition());
    leftSim.setRate(drive.getLeftVelocity());
    rightSim.setDistance(drive.getRightPosition());
    rightSim.setRate(drive.getRightVelocity());
    OnboardIMUSim.setYaw(drive.getHeading().getRadians());
    var p = drive.getPose();
    double speed = (drive.getLeftVelocity() + drive.getRightVelocity()) / 2;
    field.step(p.getX(), p.getY(), drive.getHeading().getRadians(), speed, collect, shoot);
    pose.set(new Pose3d(p));
    fuel.set(field.poses());
  }
}
