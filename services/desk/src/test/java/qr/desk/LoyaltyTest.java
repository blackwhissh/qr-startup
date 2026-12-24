package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** QR-91: a same-day repeat does not count, and the reward can be redeemed once. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-loyalty;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class LoyaltyTest {
  @Autowired private LoyaltyStore loyalty;
  @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;

  @Test
  void sameDayVisitCountsOnceAndRewardRedeemsOnce() {
    String token = loyalty.optIn("loyal-cafe");
    assertThat(loyalty.visit("loyal-cafe", token)).isTrue();
    assertThat(loyalty.visit("loyal-cafe", token)).isFalse();
    assertThat(loyalty.wallet("loyal-cafe", token).visits()).isEqualTo(1);
    assertThat(loyalty.wallet("other-cafe", token)).isNull();

    for (int day = 1; day < LoyaltyStore.REWARD_AFTER; day++) {
      jdbc.update("delete from loyalty_days where token = ?", token);
      assertThat(loyalty.visit("loyal-cafe", token)).isTrue();
    }
    assertThat(loyalty.wallet("loyal-cafe", token).rewardReady()).isTrue();
    assertThat(loyalty.redeem("loyal-cafe", token)).isTrue();
    assertThat(loyalty.redeem("loyal-cafe", token)).isFalse();

    loyalty.loadSample("loyal-cafe");
    loyalty.loadSample("loyal-cafe");
    assertThat(loyalty.samples("loyal-cafe")).hasSize(3);
    assertThat(loyalty.samples("loyal-cafe").getFirst().visits()).isEqualTo(4);
  }
}
