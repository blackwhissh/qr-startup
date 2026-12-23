package qr.desk;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Draft menu notes from aggregate counts. Sparse samples abstain. Nothing here publishes. */
final class MenuConsultant {
  private MenuConsultant() {}

  record Suggestion(String dish, String text, String metric) {}

  record Draft(boolean abstain, String reason, List<Suggestion> suggestions) {}

  static Draft draft(Map<String, Object> sample, BrandProfile published) {
    if (sample == null || Boolean.TRUE.equals(sample.get("sparse")) || published == null) {
      return new Draft(true, "The sample is too small for a menu suggestion.", List.of());
    }
    Map<String, Integer> opens = new LinkedHashMap<>();
    Object raw = sample.get("itemOpens");
    if (raw instanceof List<?> rows) {
      for (Object row : rows) {
        if (!(row instanceof Map<?, ?> item)) continue;
        String id = item.get("itemId") == null ? "" : String.valueOf(item.get("itemId"));
        opens.put(id, number(item.get("opens")));
      }
    }
    int qualified = number(sample.get("qualifiedActions"));
    int total = number(sample.get("itemOpenTotal"));
    List<Suggestion> suggestions = new ArrayList<>();
    String quiet = null;
    String quietName = null;
    String busy = null;
    String busyName = null;
    int busyOpens = -1;
    if (published.groups() != null) {
      for (BrandProfile.MenuGroup group : published.groups()) {
        if (group.items() == null) continue;
        for (BrandProfile.Dish dish : group.items()) {
          if (dish.id() == null || dish.id().isBlank()) continue;
          int count = opens.getOrDefault(dish.id(), 0);
          if (count == 0 && quiet == null) {
            quiet = dish.id();
            quietName = dish.name();
          }
          if (count > busyOpens) {
            busyOpens = count;
            busy = dish.id();
            busyName = dish.name();
          }
        }
      }
    }
    if (quiet != null) {
      suggestions.add(
          new Suggestion(
              quietName,
              "Review " + quietName + ". It had no recorded opens this week.",
              "item opens for " + quiet + ": 0; qualified actions: " + qualified));
    }
    if (busy != null && busyOpens > 0) {
      suggestions.add(
          new Suggestion(
              busyName,
              "Keep " + busyName + " easy to find. It had the most recorded opens.",
              "item opens for " + busy + ": " + busyOpens + " of " + total));
    }
    if (suggestions.isEmpty()) {
      return new Draft(true, "The published menu has no dishes to compare.", List.of());
    }
    return new Draft(false, "", suggestions);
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
