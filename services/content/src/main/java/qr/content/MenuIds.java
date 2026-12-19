package qr.content;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.json.JsonMapper;

/** Assigns stable menu group and item IDs when a brand document is missing them. */
final class MenuIds {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private MenuIds() {}

  @SuppressWarnings("unchecked")
  static String ensure(String documentJson) {
    Map<String, Object> brand = JSON.readValue(documentJson, Map.class);
    boolean changed = assign(brand);
    Object locales = brand.get("locales");
    if (locales instanceof Map<?, ?> localeMap) {
      List<Map<String, Object>> groups = groups(brand.get("menuGroups"));
      for (Object localeValue : localeMap.values()) {
        if (!(localeValue instanceof Map<?, ?>)) continue;
        Map<String, Object> locale = (Map<String, Object>) localeValue;
        changed |= alignLocale(locale, groups);
      }
    }
    return changed ? JSON.writeValueAsString(brand) : documentJson;
  }

  @SuppressWarnings("unchecked")
  private static boolean assign(Map<String, Object> brand) {
    Object raw = brand.get("menuGroups");
    if (!(raw instanceof List<?> list)) return false;
    boolean changed = false;
    Set<String> usedGroups = new LinkedHashSet<>();
    Set<String> usedItems = new LinkedHashSet<>();
    List<Object> next = new ArrayList<>();
    for (Object row : list) {
      if (!(row instanceof Map<?, ?>)) {
        next.add(row);
        continue;
      }
      Map<String, Object> group = new LinkedHashMap<>((Map<String, Object>) row);
      String id = text(group.get("id"));
      if (!valid(id) || usedGroups.contains(id)) {
        id = slug(text(group.get("title")), usedGroups, "group");
        group.put("id", id);
        changed = true;
      } else {
        usedGroups.add(id);
      }
      Object itemsRaw = group.get("items");
      if (itemsRaw instanceof List<?> items) {
        List<Object> nextItems = new ArrayList<>();
        for (Object itemRow : items) {
          if (!(itemRow instanceof Map<?, ?>)) {
            nextItems.add(itemRow);
            continue;
          }
          Map<String, Object> item = new LinkedHashMap<>((Map<String, Object>) itemRow);
          String itemId = text(item.get("id"));
          if (!valid(itemId) || usedItems.contains(itemId)) {
            itemId = slug(text(item.get("name")), usedItems, "item");
            item.put("id", itemId);
            changed = true;
          } else {
            usedItems.add(itemId);
          }
          nextItems.add(item);
        }
        group.put("items", nextItems);
      }
      next.add(group);
    }
    brand.put("menuGroups", next);
    return changed;
  }

  @SuppressWarnings("unchecked")
  private static boolean alignLocale(Map<String, Object> locale, List<Map<String, Object>> groups) {
    Object raw = locale.get("menuGroups");
    if (!(raw instanceof List<?> list) || groups.isEmpty()) return false;
    boolean changed = false;
    List<Object> next = new ArrayList<>();
    for (int i = 0; i < groups.size(); i++) {
      Map<String, Object> source = groups.get(i);
      Map<String, Object> copy =
          i < list.size() && list.get(i) instanceof Map<?, ?>
              ? new LinkedHashMap<>((Map<String, Object>) list.get(i))
              : new LinkedHashMap<>();
      String id = text(source.get("id"));
      if (!id.equals(text(copy.get("id")))) {
        copy.put("id", id);
        changed = true;
      }
      List<Map<String, Object>> sourceItems = groups(source.get("items"));
      Object itemsRaw = copy.get("items");
      List<?> localeItems = itemsRaw instanceof List<?> items ? items : List.of();
      List<Object> nextItems = new ArrayList<>();
      for (int j = 0; j < sourceItems.size(); j++) {
        Map<String, Object> sourceItem = sourceItems.get(j);
        Map<String, Object> itemCopy =
            j < localeItems.size() && localeItems.get(j) instanceof Map<?, ?>
                ? new LinkedHashMap<>((Map<String, Object>) localeItems.get(j))
                : new LinkedHashMap<>();
        String itemId = text(sourceItem.get("id"));
        if (!itemId.equals(text(itemCopy.get("id")))) {
          itemCopy.put("id", itemId);
          changed = true;
        }
        nextItems.add(itemCopy);
      }
      copy.put("items", nextItems);
      next.add(copy);
    }
    locale.put("menuGroups", next);
    return changed;
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> groups(Object raw) {
    if (!(raw instanceof List<?> list)) return List.of();
    List<Map<String, Object>> groups = new ArrayList<>();
    for (Object row : list) {
      if (row instanceof Map<?, ?> map) groups.add((Map<String, Object>) map);
    }
    return groups;
  }

  private static boolean valid(String id) {
    return id.matches("[a-z0-9-]{1,40}");
  }

  private static String slug(String title, Set<String> used, String fallback) {
    String base =
        Normalizer.normalize(title, Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "")
            .toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-")
            .replaceAll("^-|-$", "");
    if (base.length() > 24) base = base.substring(0, 24).replaceAll("-$", "");
    if (base.isBlank()) base = fallback;
    String id = base;
    int n = 2;
    while (used.contains(id)) {
      id = base + "-" + n;
      n += 1;
    }
    used.add(id);
    return id;
  }

  private static String text(Object value) {
    return value instanceof String s ? s : "";
  }
}
