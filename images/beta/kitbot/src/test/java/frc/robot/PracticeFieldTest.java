package frc.robot;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PracticeFieldTest {
  @Test
  void intakeFlightAndLanding() {
    PracticeField field = new PracticeField();
    field.step(0, 0, 0, 0, true, false);
    assertFalse(field.loaded());
    field.step(0.55, 0, 0, 0, false, false);
    assertFalse(field.loaded());
    field.step(0.55, 0, 0, 0, true, false);
    assertTrue(field.loaded());
    field.step(0.55, 0, 0, 1, false, true);
    assertFalse(field.loaded());
    for (int i = 0; i < 25; i++) field.step(0, 0, 0, 0, false, false);
    assertEquals(2.8, field.poses()[0].getX(), 1e-8);
    assertEquals(3 - 9.81 / 8, field.poses()[0].getZ(), 1e-8);
    for (int i = 0; i < 50; i++) field.step(0, 0, 0, 0, false, false);
    assertEquals(0.075, field.poses()[0].getZ());
    assertEquals(3, field.poses().length);
  }
}
