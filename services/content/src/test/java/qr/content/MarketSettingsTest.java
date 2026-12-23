package qr.content;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class MarketSettingsTest {
  @Test
  void germanAndGeorgianMarketsKeepTheirCurrencyAndAddress() {
    MarketSettings.Resolved de = MarketSettings.resolve("DE", null, null, null);
    MarketSettings.Resolved ge = MarketSettings.resolve("ge", null, null, null);
    assertThat(de.currency()).isEqualTo("EUR");
    assertThat(de.language()).isEqualTo("de");
    assertThat(MarketSettings.formatAddress(de, "Marktplatz 1", "57072", "Siegen", "Marktplatz 1"))
        .isEqualTo("Marktplatz 1, 57072 Siegen");
    assertThat(ge.currency()).isEqualTo("GEL");
    assertThat(ge.language()).isEqualTo("ka");
    assertThat(MarketSettings.formatAddress(ge, "Stalini 4", "1400", "Gori", "Stalini 4"))
        .isEqualTo("Stalini 4, Gori");
  }

  @Test
  void berlinClockJumpsAtDaylightStartAndTbilisiDoesNot() {
    MarketSettings.Resolved de = MarketSettings.resolve("DE", null, null, null);
    MarketSettings.Resolved ge = MarketSettings.resolve("GE", null, null, null);
    assertThat(MarketSettings.localClock(de, Instant.parse("2026-03-29T00:30:00Z"))).isEqualTo("01:30");
    assertThat(MarketSettings.localClock(de, Instant.parse("2026-03-29T01:30:00Z"))).isEqualTo("03:30");
    assertThat(MarketSettings.localClock(ge, Instant.parse("2026-03-29T01:30:00Z"))).isEqualTo("05:30");
  }

  @Test
  void unknownMarketDoesNotAssumeEuroOrBerlin() {
    MarketSettings.Resolved unknown = MarketSettings.resolve("XX", null, null, "Not/AZone");
    assertThat(unknown.fallback()).isTrue();
    assertThat(unknown.currency()).isEmpty();
    assertThat(unknown.language()).isEqualTo("en");
    assertThat(unknown.timezone()).isEqualTo("UTC");
    assertThat(MarketSettings.formatAddress(unknown, "Harbor Road 9", "", "Elsewhere", "Harbor Road 9"))
        .isEqualTo("Harbor Road 9");
  }
}
