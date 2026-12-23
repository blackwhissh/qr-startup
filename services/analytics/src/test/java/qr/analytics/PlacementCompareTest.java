package qr.analytics;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** QR-38: the placement comparison reconciles to raw events and leaves a zero-open rate empty. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:analytics-placement-compare;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9"
    })
class PlacementCompareTest {
  private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

  @Autowired private CompanyRepository companies;
  @Autowired private AnalyticsService analytics;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void controlledDatasetReconcilesAndZeroOpensHaveNoRate() {
    long companyId = companies.insert("compare-cafe", "Compare Cafe", "cafe", "Europe/Berlin", "de");
    LocalDate day = LocalDate.now(BERLIN);
    long noon = day.atTime(12, 0).atZone(BERLIN).toInstant().toEpochMilli();
    insert(companyId, noon, "scan", "menu", "aaaaaaaaaaaa", 1, "Table 1", "lunch", "known");
    insert(companyId, noon + 1, "scan", "menu", "aaaaaaaaaaaa", 1, "Table 1", "lunch", "known");
    insert(companyId, noon + 2, "click", "menu", "aaaaaaaaaaaa", 1, "Table 1", "lunch", "known");
    insert(companyId, noon + 3, "click", "review", "bbbbbbbbbbbb", 1, "Bill", "lunch", "known");
    insert(companyId, noon + 4, "scan", "menu", "cccccccccccc", 1, "Table 2", "dinner", "known");
    insert(companyId, noon + 5, "scan", "menu", "", 0, "", "", "legacy");

    Map<String, Object> report = analytics.placementCompare("compare-cafe", 7, day, day, "", "");
    int raw =
        jdbc.queryForObject(
            "select count(*) from events where company_id = ? and occurred_at >= ? and occurred_at < ?",
            Integer.class,
            companyId,
            day.atStartOfDay(BERLIN).toInstant().toEpochMilli(),
            day.plusDays(1).atStartOfDay(BERLIN).toInstant().toEpochMilli());
    assertThat(report.get("rawEvents")).isEqualTo(raw);
    assertThat(report.get("opens")).isEqualTo(4);
    assertThat(report.get("actions")).isEqualTo(2);
    assertThat(((Number) report.get("opens")).intValue() + ((Number) report.get("actions")).intValue())
        .isEqualTo(raw);

    @SuppressWarnings("unchecked")
    List<Map<String, Object>> rows = (List<Map<String, Object>>) report.get("rows");
    int rowOpens = rows.stream().mapToInt(row -> ((Number) row.get("opens")).intValue()).sum();
    int rowActions = rows.stream().mapToInt(row -> ((Number) row.get("actions")).intValue()).sum();
    assertThat(rowOpens).isEqualTo(4);
    assertThat(rowActions).isEqualTo(2);

    Map<String, Object> bill = row(rows, "Bill");
    assertThat(bill.get("opens")).isEqualTo(0);
    assertThat(bill.get("actions")).isEqualTo(1);
    assertThat(bill.get("actionRate")).isNull();

    Map<String, Object> table = row(rows, "Table 1");
    assertThat(table.get("opens")).isEqualTo(2);
    assertThat(table.get("actions")).isEqualTo(1);
    assertThat(((Number) table.get("actionRate")).doubleValue()).isEqualTo(0.5);

    Map<String, Object> lunch = analytics.placementCompare("compare-cafe", 7, day, day, "lunch", "");
    assertThat(lunch.get("rawEvents")).isEqualTo(4);
    Map<String, Object> onlyTable =
        analytics.placementCompare("compare-cafe", 7, day, day, "", "aaaaaaaaaaaa");
    assertThat(onlyTable.get("rawEvents")).isEqualTo(3);
    assertThat(onlyTable.get("opens")).isEqualTo(2);

    @SuppressWarnings("unchecked")
    Map<String, String> definitions = (Map<String, String>) report.get("definitions");
    assertThat(definitions.get("actions")).contains("Not a purchase and not a posted review");
    assertThat(definitions.values()).noneMatch(text -> text.toLowerCase().contains("purchase count"));
  }

  private static Map<String, Object> row(List<Map<String, Object>> rows, String label) {
    return rows.stream().filter(item -> label.equals(item.get("label"))).findFirst().orElseThrow();
  }

  private void insert(
      long companyId,
      long at,
      String name,
      String entry,
      String placementId,
      int revision,
      String label,
      String campaign,
      String state) {
    jdbc.update(
        """
        insert into events (
          occurred_at, company_id, name, actor, placement, target, device, language,
          placement_id, placement_revision, placement_label, placement_campaign, destination, placement_state)
        values (?, ?, ?, 'guest', ?, '', 'phone', 'de', ?, ?, ?, ?, '', ?)
        """,
        at,
        companyId,
        name,
        entry,
        placementId,
        revision,
        label,
        campaign,
        state);
  }
}
