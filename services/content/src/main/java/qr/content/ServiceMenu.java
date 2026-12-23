package qr.content;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Picks the live service menu. Windows are half-open. A later start wins an overlap. */
public final class ServiceMenu {
  private ServiceMenu() {}

  @SuppressWarnings("unchecked")
  public static List<Map<String, Object>> resolve(Map<String, Object> brand, Instant instant) {
    Object scheduleValue = brand.get("menuSchedule");
    if (!(scheduleValue instanceof Map<?, ?> schedule)) {
      return groups(brand.get("menuGroups"));
    }
    ZoneId zone = zone(brand.get("timezone"));
    LocalDateTime local = LocalDateTime.ofInstant(instant, zone);
    Map<String, Object> special = pick(list(schedule.get("specials")), local, true);
    Map<String, Object> service = special != null ? special : pick(list(schedule.get("services")), local, false);
    List<Map<String, Object>> selected =
        service != null ? groups(service.get("groups")) : groups(brand.get("menuGroups"));
    for (Map<String, Object> seasonal : list(schedule.get("seasonal"))) {
      if (seasonalActive(seasonal, local.toLocalDate()) && seasonal.get("group") instanceof Map<?, ?> group) {
        selected.add((Map<String, Object>) group);
      }
    }
    return selected;
  }

  public static String selectedId(Map<String, Object> brand, Instant instant) {
    Object scheduleValue = brand.get("menuSchedule");
    if (!(scheduleValue instanceof Map<?, ?> schedule)) {
      return "default";
    }
    ZoneId zone = zone(brand.get("timezone"));
    LocalDateTime local = LocalDateTime.ofInstant(instant, zone);
    Map<String, Object> special = pick(list(schedule.get("specials")), local, true);
    if (special != null) {
      return String.valueOf(special.get("id"));
    }
    Map<String, Object> service = pick(list(schedule.get("services")), local, false);
    return service == null ? "default" : String.valueOf(service.get("id"));
  }

  private static Map<String, Object> pick(List<Map<String, Object>> rows, LocalDateTime local, boolean dated) {
    List<Candidate> matches = new ArrayList<>();
    for (int index = 0; index < rows.size(); index++) {
      Map<String, Object> row = rows.get(index);
      if (dated) {
        String start = text(row.get("start"));
        String end = text(row.get("end"));
        String now = local.toString().substring(0, 16);
        if (!start.isEmpty() && !end.isEmpty() && now.compareTo(start) >= 0 && now.compareTo(end) < 0) {
          matches.add(new Candidate(row, index, start));
        }
      } else if (inClockWindow(row, local.toLocalTime())) {
        matches.add(new Candidate(row, index, text(row.get("start"))));
      }
    }
    if (matches.isEmpty()) {
      return null;
    }
    matches.sort(Comparator.comparing((Candidate item) -> item.startKey).reversed().thenComparing(item -> item.index, Comparator.reverseOrder()));
    return matches.get(0).row;
  }

  private static boolean inClockWindow(Map<String, Object> row, LocalTime time) {
    int start = minutes(text(row.get("start")));
    int end = minutes(text(row.get("end")));
    int now = time.getHour() * 60 + time.getMinute();
    if (start == end) {
      return false;
    }
    if (end > start) {
      return now >= start && now < end;
    }
    return now >= start || now < end;
  }

  private static boolean seasonalActive(Map<String, Object> row, LocalDate date) {
    String start = text(row.get("startDate"));
    String end = text(row.get("endDate"));
    if (start.isEmpty() || end.isEmpty()) {
      return false;
    }
    String day = date.toString();
    return day.compareTo(start) >= 0 && day.compareTo(end) <= 0;
  }

  private static ZoneId zone(Object value) {
    try {
      return ZoneId.of(value == null || text(value).isEmpty() ? "UTC" : text(value));
    } catch (RuntimeException ignored) {
      return ZoneId.of("UTC");
    }
  }

  private static int minutes(String value) {
    String[] bits = (value.isEmpty() ? "00:00" : value).split(":");
    return Integer.parseInt(bits[0]) * 60 + (bits.length > 1 ? Integer.parseInt(bits[1]) : 0);
  }

  private static String text(Object value) {
    return value == null ? "" : String.valueOf(value);
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Object value) {
    if (!(value instanceof List<?> rows)) {
      return List.of();
    }
    List<Map<String, Object>> out = new ArrayList<>();
    for (Object row : rows) {
      if (row instanceof Map<?, ?> map) {
        out.add((Map<String, Object>) map);
      }
    }
    return out;
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> groups(Object value) {
    return new ArrayList<>(list(value));
  }

  private record Candidate(Map<String, Object> row, int index, String startKey) {}
}
