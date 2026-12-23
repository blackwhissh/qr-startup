package qr.analytics;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Aggregate menu sample for QR-82. Sparse weeks stay marked sparse. */
public final class MenuSample {
  public static final int MINIMUM = 20;

  private MenuSample() {}

  public static Map<String, Object> fromWeekly(Map<String, Object> weekly) {
    int qualified = number(weekly.get("qualifiedActions"));
    int opens = 0;
    Object raw = weekly.get("itemOpens");
    if (raw instanceof List<?> rows) {
      for (Object row : rows) {
        if (row instanceof Map<?, ?> item) opens += number(item.get("opens"));
      }
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("company", weekly.get("company"));
    body.put("from", weekly.get("from"));
    body.put("to", weekly.get("to"));
    body.put("qualifiedActions", qualified);
    body.put("itemOpens", raw == null ? List.of() : raw);
    body.put("itemOpenTotal", opens);
    body.put("minimum", MINIMUM);
    body.put("sparse", qualified < MINIMUM || opens < MINIMUM);
    return body;
  }

  private static int number(Object value) {
    if (value instanceof Number number) return number.intValue();
    if (value == null) return 0;
    try {
      return Integer.parseInt(String.valueOf(value));
    } catch (NumberFormatException error) {
      return 0;
    }
  }
}
