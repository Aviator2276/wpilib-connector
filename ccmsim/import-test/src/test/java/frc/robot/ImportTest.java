package frc.robot;

import static org.junit.jupiter.api.Assertions.*;
import org.chargingcourses.ccmsim.Drive;
import org.junit.jupiter.api.Test;
import org.wpilib.hardware.hal.HAL;
import org.wpilib.hardware.discrete.PWM;
import org.wpilib.hardware.rotation.QuadratureEncoder;
import org.wpilib.simulation.PWMSim;
import org.wpilib.simulation.QuadratureEncoderSim;

class ImportTest {
  @Test void appliedOutputChangesRobotReading() {
    HAL.initialize();
    try (var motor = new PWM(0); var encoder = new QuadratureEncoder(4, 5)) {
      var output = new PWMSim(motor);
      var feedback = new QuadratureEncoderSim(encoder);
      encoder.setDistancePerPulse(0.0001);
      var drive = new Drive.Config(0.6, 0.35, 0.15);
      double previous = -1;
      for (int pulse : new int[]{1500, 1750, 2000}) {
        motor.setPulseTimeMicroseconds(pulse);
        double volts = (output.getPulseMicrosecond() - 1500) * 12.0 / 500;
        var state = new Drive.State(0, 0, 0, 0, 0, 0, 0);
        for (int i = 0; i < 50; ++i) state = Drive.advance(drive, state, volts, volts, 0.02);
        feedback.setDistance(state.leftMeters());
        assertEquals(state.leftMeters(), encoder.getDistance(), 0.00011);
        assertTrue(encoder.getDistance() > previous);
        previous = encoder.getDistance();
        System.out.println("PWM " + pulse + " us, robot encoder " + previous + " m");
      }
    }
  }
}
