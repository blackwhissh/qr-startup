package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** QR-86: sample roster stays labeled, and an approved swap changes only that shift. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-roster;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class RosterTest {
  @Autowired private RosterStore roster;

  @Test
  void sampleLoadsOnceAndApprovedSwapStaysOnThatLocation() {
    roster.loadSample("roster-cafe");
    roster.loadSample("roster-cafe");
    assertThat(roster.shifts("roster-cafe")).hasSize(4);
    assertThat(roster.shifts("roster-cafe")).allMatch(RosterStore.Shift::sample);
    assertThat(roster.shifts("other-cafe")).isEmpty();

    long mondayMorning = roster.shifts("roster-cafe").getFirst().id();
    assertThat(roster.requestSwap("other-cafe", mondayMorning, "Nino")).isFalse();
    assertThat(roster.requestSwap("roster-cafe", mondayMorning, "Nino")).isTrue();
    long swapId = roster.swaps("roster-cafe").getFirst().id();
    assertThat(roster.approve("roster-cafe", swapId)).isTrue();
    assertThat(roster.approve("roster-cafe", swapId)).isFalse();
    assertThat(roster.shifts("roster-cafe").getFirst().staff()).isEqualTo("Nino");
    assertThat(roster.shifts("roster-cafe").get(1).staff()).isEqualTo("Jonas");
  }
}
