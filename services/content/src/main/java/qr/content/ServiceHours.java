package qr.content;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Opening windows use the guest-card clock, Europe/Berlin, half-open on the close minute. */
public final class ServiceHours {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  static final ZoneId GUEST_CLOCK = ZoneId.of("Europe/Berlin");

  private ServiceHours() {}

  public static boolean open(String documentJson, Instant instant) {
    try {
      JsonNode hours = JSON.readTree(documentJson).path("hours");
      if (!hours.isArray() || hours.isEmpty()) return false;
      ZonedDateTime local = instant.atZone(GUEST_CLOCK);
      int day = local.getDayOfWeek() == DayOfWeek.SUNDAY ? 0 : local.getDayOfWeek().getValue();
      int minutes = local.getHour() * 60 + local.getMinute();
      for (JsonNode block : hours) {
        if (matches(block, day, minutes)) return true;
      }
      return false;
    } catch (RuntimeException error) {
      return false;
    }
  }

  public static String phone(String documentJson) {
    try {
      JsonNode actions = JSON.readTree(documentJson).path("actions");
      if (!actions.isArray()) return "";
      for (JsonNode action : actions) {
        String href = action.path("href").asText("");
        if (href.startsWith("tel:")) return href;
      }
      return "";
    } catch (RuntimeException error) {
      return "";
    }
  }

  public static String fallback(String phone) {
    if (phone == null || phone.isBlank()) {
      return "Service is closed. Please come back during opening hours.";
    }
    return "Service is closed. Call the venue if you need help.";
  }

  private static boolean matches(JsonNode block, int day, int minutes) {
    int start = minutes(block.path("open").asText(block.path("start").asText("")));
    int end = minutes(block.path("close").asText(block.path("end").asText("")));
    boolean listed = false;
    for (JsonNode item : block.path("days")) {
      if (item.asInt(-1) == day) listed = true;
    }
    if (listed && minutes >= start && minutes < Math.min(end, 1440)) return true;
    if (end > 1440) {
      int previous = (day + 6) % 7;
      boolean previousListed = false;
      for (JsonNode item : block.path("days")) {
        if (item.asInt(-1) == previous) previousListed = true;
      }
      if (previousListed && minutes < end - 1440) return true;
    }
    return false;
  }

  private static int minutes(String value) {
    String[] parts = value.split(":");
    if (parts.length < 2) return 0;
    return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
  }
}
