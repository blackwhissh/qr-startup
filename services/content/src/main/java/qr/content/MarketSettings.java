package qr.content;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

/** Language, currency, address format, and timezone for one location. Unknown markets do not assume EUR. */
public final class MarketSettings {
  public record Resolved(
      String code,
      String language,
      String currency,
      String addressFormat,
      String timezone,
      boolean fallback) {}

  private static final Map<String, Resolved> KNOWN =
      Map.of(
          "DE", new Resolved("DE", "de", "EUR", "de", "Europe/Berlin", false),
          "GE", new Resolved("GE", "ka", "GEL", "ge", "Asia/Tbilisi", false));

  private MarketSettings() {}

  public static Resolved resolve(String market, String language, String currency, String timezone) {
    String code = market == null ? "" : market.trim().toUpperCase(Locale.ROOT);
    Resolved known = KNOWN.get(code);
    if (known != null) {
      return new Resolved(
          known.code(),
          blank(language) ? known.language() : language.trim(),
          blank(currency) ? known.currency() : currency.trim().toUpperCase(Locale.ROOT),
          known.addressFormat(),
          blank(timezone) ? known.timezone() : timezone.trim(),
          false);
    }
    String zone = blank(timezone) || !validZone(timezone) ? "UTC" : timezone.trim();
    return new Resolved(
        "unknown",
        blank(language) ? "en" : language.trim(),
        blank(currency) ? "" : currency.trim().toUpperCase(Locale.ROOT),
        "unknown",
        zone,
        true);
  }

  public static String formatAddress(Resolved market, String street, String postal, String city, String stored) {
    String line = street == null ? "" : street.trim();
    String code = postal == null ? "" : postal.trim();
    String locality = city == null ? "" : city.trim();
    if ("de".equals(market.addressFormat())) {
      String tail = (code + " " + locality).trim();
      if (line.isEmpty()) {
        return tail;
      }
      return tail.isEmpty() ? line : line + ", " + tail;
    }
    if ("ge".equals(market.addressFormat())) {
      if (line.isEmpty()) {
        return locality;
      }
      return locality.isEmpty() ? line : line + ", " + locality;
    }
    if (stored != null && !stored.isBlank()) {
      return stored.trim();
    }
    return line;
  }

  public static ZonedDateTime localTime(Resolved market, Instant instant) {
    return instant.atZone(ZoneId.of(market.timezone()));
  }

  public static String localClock(Resolved market, Instant instant) {
    return localTime(market, instant).format(DateTimeFormatter.ofPattern("HH:mm"));
  }

  private static boolean validZone(String timezone) {
    try {
      ZoneId.of(timezone.trim());
      return true;
    } catch (RuntimeException ignored) {
      return false;
    }
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }
}
