package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** QR-84: expiry restores the fallback, and redemptions stay separate from actions. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-promo;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class PromotionTest {
  @Autowired private PromotionStore promotions;

  @Test
  void expiryRestoresFallbackAndRedemptionIsCountedOnce() {
    long now = System.currentTimeMillis();
    promotions.save("promo-cafe", "Evening", "Free pastry", now - 1_000, "/places/cafe/", "evening");
    assertThat(promotions.active(promotions.current("promo-cafe"), now)).isFalse();
    assertThat(promotions.open("promo-cafe", "table-1")).isNull();
    assertThat(promotions.fallback("promo-cafe")).isEqualTo("/places/cafe/");

    promotions.save("promo-cafe", "Evening", "Free pastry", now + 60_000, "/places/cafe/", "evening");
    String code = promotions.open("promo-cafe", "table-1");
    assertThat(code).isNotBlank();
    assertThat(promotions.redeem("promo-cafe", code)).isTrue();
    assertThat(promotions.redeem("promo-cafe", code)).isFalse();
    PromotionStore.Counts counts = promotions.counts("promo-cafe");
    assertThat(counts.actions()).isEqualTo(1);
    assertThat(counts.redemptions()).isEqualTo(1);
  }
}
