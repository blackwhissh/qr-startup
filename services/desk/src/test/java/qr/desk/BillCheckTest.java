package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** QR-90: comparison stays hidden until enabled, and a correction records a false positive. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-bill;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class BillCheckTest {
  @Autowired private BillCheckStore bills;

  @Test
  void hiddenUntilExposedAndCorrectionCountsAsFalsePositive() {
    bills.loadSample("bill-cafe");
    bills.loadSample("bill-cafe");
    assertThat(bills.receipts("bill-cafe")).hasSize(3);
    assertThat(bills.exposed("bill-cafe")).isFalse();
    assertThat(bills.dispute("bill-cafe", "BILLCAFEMISS1", "Cake price looks high")).isFalse();
    assertThat(bills.find("other-cafe", "BILLCAFEMISS1")).isNull();

    bills.expose("bill-cafe", true);
    BillCheckStore.Receipt match = bills.find("bill-cafe", "billcafematch1");
    assertThat(match.flagged()).isFalse();
    assertThat(bills.dispute("bill-cafe", "BILLCAFEMISS1", "Cake price looks high")).isTrue();
    assertThat(bills.correct("bill-cafe", "BILLCAFEFALSE1")).isTrue();

    BillCheckStore.Rate rate = bills.rate("bill-cafe");
    assertThat(rate.flagged()).isEqualTo(2);
    assertThat(rate.falsePositives()).isEqualTo(1);
    assertThat(rate.rate()).isGreaterThan(BillCheckStore.MAX_FALSE_POSITIVE);
    assertThat(bills.disputes("bill-cafe").getFirst().status()).isEqualTo("open");
  }
}
