package frc.robot;

import static org.junit.jupiter.api.Assertions.*;
import org.chargingcourses.ccmsim.Drive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.wpilib.command3.Scheduler;
import org.wpilib.framework.OpModeRobot;
import org.wpilib.hardware.hal.HAL;

/** Exercises only the beta scheduler and callback order, without any KitBot commands. */
class CallbackTest {
  static final class Probe extends OpModeRobot {
    int cycles;
    int steps;
    Drive.State state;

    @Override public void simulationStart() {
      state = new Drive.State(0, 0, 0, 0, 0, 0, 0);
    }

    @Override public void robotPeriodic() {
      Scheduler.getDefault().run();
      cycles++;
    }

    @Override public void simulationPeriodic() {
      assertEquals(++steps, cycles);
      state = Drive.advance(new Drive.Config(0.6, 0.35, 0.15), state, 0, 0, 0.02);
      if (steps == 5) endCompetition();
    }
  }

  @Test @Timeout(15) void simulationFollowsScheduler() {
    HAL.initialize();
    try (var robot = new Probe()) {
      robot.startCompetition();
      assertEquals(5, robot.steps);
      assertEquals(0, robot.state.x());
    }
  }
}
