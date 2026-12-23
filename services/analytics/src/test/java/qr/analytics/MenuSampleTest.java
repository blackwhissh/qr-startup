package qr.analytics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MenuSampleTest {
  @Test
  void sparseWhenEitherCountIsBelowTheMinimum() {
    Map<String, Object> sparse =
        MenuSample.fromWeekly(
            Map.of(
                "company", "cafe",
                "qualifiedActions", 19,
                "itemOpens", List.of(Map.of("itemId", "soup", "opens", 19))));
    assertEquals(true, sparse.get("sparse"));
    Map<String, Object> ready =
        MenuSample.fromWeekly(
            Map.of(
                "company", "cafe",
                "qualifiedActions", 40,
                "itemOpens", List.of(Map.of("itemId", "soup", "opens", 12), Map.of("itemId", "bread", "opens", 8))));
    assertEquals(false, ready.get("sparse"));
    assertEquals(20, ready.get("itemOpenTotal"));
    assertTrue(((List<?>) ready.get("itemOpens")).size() == 2);
  }
}
