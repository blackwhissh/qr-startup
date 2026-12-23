package qr.content;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class ServiceHoursTest {
  private static final String HOURS =
      """
      {"hours":[{"days":[6],"open":"08:00","close":"23:00"}],"actions":[{"href":"tel:+492711234567"}]}
      """;

  @Test
  void saturdayMorningIsClosedAndLateMorningIsOpen() {
    assertFalse(ServiceHours.open(HOURS, Instant.parse("2026-12-19T06:30:00Z")));
    assertTrue(ServiceHours.open(HOURS, Instant.parse("2026-12-19T09:00:00Z")));
    assertTrue(ServiceHours.fallback(ServiceHours.phone(HOURS)).contains("Call the venue"));
  }
}
