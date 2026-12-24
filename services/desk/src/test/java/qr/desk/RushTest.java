package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** QR-87: holdout error is recorded, and a winning weekday baseline makes the check abstain. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-rush;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class RushTest {
  @Autowired private RushStore rush;

  @Test
  void emptySampleAbstainsAndWeekdayBaselineWinsOnTheDemonstrationWeek() {
    RushStore.Result empty = rush.evaluate("rush-cafe");
    assertThat(empty.ready()).isFalse();
    assertThat(empty.abstain()).isTrue();

    rush.loadSample("rush-cafe");
    rush.loadSample("rush-cafe");
    assertThat(rush.rows("rush-cafe")).hasSize(80);
    assertThat(rush.rows("other-cafe")).isEmpty();

    RushStore.Result result = rush.evaluate("rush-cafe");
    assertThat(result.ready()).isTrue();
    assertThat(result.baselineError()).isLessThanOrEqualTo(result.modelError());
    assertThat(result.abstain()).isTrue();
    assertThat(result.note()).contains("baseline");
  }
}
