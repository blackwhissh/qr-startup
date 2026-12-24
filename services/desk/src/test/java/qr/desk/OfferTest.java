package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** QR-88: a surplus offer stays hidden until food-safety review, and a cancel hides it again. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-offer;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class OfferTest {
  @Autowired private OfferStore offers;

  @Test
  void unreviewedOfferStaysHiddenAndCancelRemovesIt() {
    offers.loadSample("offer-cafe");
    offers.loadSample("offer-cafe");
    assertThat(offers.visible(offers.current("offer-cafe"))).isFalse();
    assertThat(offers.claim("offer-cafe")).isFalse();
    assertThat(offers.current("other-cafe")).isNull();

    offers.reviewSafety("offer-cafe");
    assertThat(offers.visible(offers.current("offer-cafe"))).isTrue();
    assertThat(offers.claim("offer-cafe")).isTrue();
    assertThat(offers.cancelClaim("offer-cafe")).isTrue();
    assertThat(offers.marginCents(offers.current("offer-cafe"))).isEqualTo(0);

    offers.claim("offer-cafe");
    assertThat(offers.marginCents(offers.current("offer-cafe"))).isEqualTo(250);
    offers.cancelOffer("offer-cafe");
    assertThat(offers.visible(offers.current("offer-cafe"))).isFalse();
    assertThat(offers.current("offer-cafe").cancellations()).isEqualTo(1);
  }
}
