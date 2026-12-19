package qr.desk;

import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** QR-60: German, English, and Georgian UI strings. */
public final class UiCatalog {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Map<String, Map<String, String>> MESSAGES = load();

  private UiCatalog() {}

  public static String lang(String raw) {
    if (raw == null) return "en";
    String value = raw.trim().toLowerCase();
    if (value.startsWith("de")) return "de";
    if (value.startsWith("ka")) return "ka";
    return "en";
  }

  public static String text(String lang, String key) {
    Map<String, String> row = MESSAGES.get(key);
    if (row == null) return key;
    String chosen = lang(lang);
    String value = row.get(chosen);
    if (value == null || value.isBlank()) value = row.get("en");
    return value == null ? key : value;
  }

  public static Map<String, Map<String, String>> messages() {
    return MESSAGES;
  }

  public static String money(String lang, long minor, String currency) {
    String chosen = lang(lang);
    long major = minor / 100;
    String fraction = String.format("%02d", Math.abs(minor % 100));
    String symbol = "GEL".equals(currency) ? "₾" : "EUR".equals(currency) ? "€" : currency;
    if ("en".equals(chosen)) return symbol + major + "." + fraction;
    return major + "," + fraction + " " + symbol;
  }

  private static Map<String, Map<String, String>> load() {
    try (InputStream in = UiCatalog.class.getResourceAsStream("/i18n/messages.json")) {
      if (in == null) throw new IllegalStateException("Missing locale catalog");
      JsonNode root = JSON.readTree(in);
      Map<String, Map<String, String>> out = new LinkedHashMap<>();
      root.properties()
          .forEach(
              entry -> {
                Map<String, String> row = new LinkedHashMap<>();
                entry.getValue().properties().forEach(lang -> row.put(lang.getKey(), lang.getValue().asString()));
                out.put(entry.getKey(), Map.copyOf(row));
              });
      return Map.copyOf(out);
    } catch (Exception error) {
      throw new IllegalStateException("Locale catalog could not be read", error);
    }
  }
}
