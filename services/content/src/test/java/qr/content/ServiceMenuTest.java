package qr.content;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ServiceMenuTest {
  private final Map<String, Object> brand = fixture();

  @Test
  void boundaryMovesToTheNextMenuAtTheEndMinute() {
    assertThat(ServiceMenu.selectedId(brand, Instant.parse("2026-12-19T09:59:00Z"))).isEqualTo("breakfast");
    assertThat(ServiceMenu.selectedId(brand, Instant.parse("2026-12-19T10:00:00Z"))).isEqualTo("lunch");
  }

  @Test
  void overlappingSpecialWinsUntilItEnds() {
    assertThat(ServiceMenu.selectedId(brand, Instant.parse("2026-12-19T11:30:00Z"))).isEqualTo("soup");
    assertThat(ServiceMenu.selectedId(brand, Instant.parse("2026-12-19T13:00:00Z"))).isEqualTo("lunch");
  }

  @Test
  void expiredSpecialLeavesTheServiceMenu() {
    assertThat(ServiceMenu.selectedId(brand, Instant.parse("2026-12-20T11:30:00Z"))).isEqualTo("lunch");
  }

  @Test
  void overnightDinnerStaysSelectedAfterMidnight() {
    assertThat(ServiceMenu.selectedId(brand, Instant.parse("2026-12-19T23:30:00Z"))).isEqualTo("dinner");
    assertThat(ServiceMenu.selectedId(brand, Instant.parse("2026-12-20T00:30:00Z"))).isEqualTo("dinner");
    assertThat(ServiceMenu.selectedId(brand, Instant.parse("2026-12-20T01:00:00Z"))).isEqualTo("default");
  }

  @Test
  void seasonalItemAppearsOnlyInsideItsDates() {
    List<Map<String, Object>> spring = ServiceMenu.resolve(brand, Instant.parse("2026-05-01T10:30:00Z"));
    List<Map<String, Object>> summer = ServiceMenu.resolve(brand, Instant.parse("2026-07-01T10:30:00Z"));
    assertThat(spring.stream().map(group -> group.get("id"))).contains("spargel");
    assertThat(summer.stream().map(group -> group.get("id"))).doesNotContain("spargel");
  }

  private static Map<String, Object> fixture() {
    return Map.of(
        "timezone", "Europe/Berlin",
        "menuGroups", List.of(group("all-day", "Ganztags")),
        "menuSchedule",
            Map.of(
                "services",
                List.of(
                    service("breakfast", "08:00", "11:00"),
                    service("lunch", "11:00", "17:00"),
                    service("dinner", "22:00", "02:00")),
                "specials",
                List.of(
                    Map.of(
                        "id", "soup",
                        "start", "2026-12-19T12:00",
                        "end", "2026-12-19T14:00",
                        "groups", List.of(group("soup", "Suppe")))),
                "seasonal",
                List.of(
                    Map.of(
                        "id", "spargel",
                        "startDate", "2026-04-01",
                        "endDate", "2026-06-15",
                        "group", group("spargel", "Spargel")))));
  }

  private static Map<String, Object> service(String id, String start, String end) {
    return Map.of("id", id, "start", start, "end", end, "groups", List.of(group(id, id)));
  }

  private static Map<String, Object> group(String id, String title) {
    return Map.of("id", id, "title", title, "items", List.of(Map.of("id", id + "-item", "name", title)));
  }
}
