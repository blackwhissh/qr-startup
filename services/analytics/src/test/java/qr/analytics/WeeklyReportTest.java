package qr.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** QR-66: known events reconcile to both files, and a quiet code is inspect rather than broken. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:analytics-weekly;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9"
    })
class WeeklyReportTest {
  private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

  @Autowired private CompanyRepository companies;
  @Autowired private WeeklyReportService weekly;
  @Autowired private JdbcTemplate jdbc;
  @MockitoBean private PlacementLookup placements;

  @Test
  void knownEventsMatchBothFilesAndQuietCodeIsInspect() {
    long companyId = companies.insert("weekly-cafe", "Weekly Cafe", "cafe", "Europe/Berlin", "de");
    long at = LocalDate.now(BERLIN).atTime(11, 0).atZone(BERLIN).toInstant().toEpochMilli();
    insert(companyId, at, "scan", "", "aaaaaaaaaaaa");
    insert(companyId, at + 1, "click", "item:soup", "aaaaaaaaaaaa");
    insert(companyId, at + 2, "click", "review", "aaaaaaaaaaaa");
    when(placements.list("weekly-cafe"))
        .thenReturn(
            List.of(
                new PlacementLookup.Placement(
                    "aaaaaaaaaaaa", "weekly-cafe", "weekly-cafe", "lunch", "Table 1", "/menu", false, 1),
                new PlacementLookup.Placement(
                    "bbbbbbbbbbbb", "weekly-cafe", "weekly-cafe", "lunch", "Table 9", "/menu", false, 1)));

    Map<String, Object> report = weekly.report("weekly-cafe");
    assertThat(report.get("qualifiedActions")).isEqualTo(2);
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> items = (List<Map<String, Object>>) report.get("itemOpens");
    assertThat(items).anyMatch(row -> "soup".equals(row.get("itemId")) && Integer.valueOf(1).equals(row.get("opens")));
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> codes = (List<Map<String, Object>>) report.get("placements");
    assertThat(codes)
        .anyMatch(
            row ->
                "bbbbbbbbbbbb".equals(row.get("placementId"))
                    && "inspect".equals(row.get("health"))
                    && Integer.valueOf(0).equals(row.get("opens")));
    assertThat(String.valueOf(report.get("note"))).contains("inspect");

    String pdf = new String(weekly.export("weekly-cafe", "pdf").bytes(), StandardCharsets.ISO_8859_1);
    String xlsx = unzip(weekly.export("weekly-cafe", "xlsx").bytes());
    for (String body : List.of(pdf, xlsx)) {
      assertThat(body).contains("soup");
      assertThat(body).contains("Qualified actions");
      assertThat(body).contains("inspect");
      assertThat(body).contains("bbbbbbbbbbbb");
      assertThat(body.toLowerCase()).doesNotContain("broken");
    }
  }

  private void insert(long companyId, long at, String name, String target, String placementId) {
    jdbc.update(
        """
        insert into events (occurred_at, company_id, name, actor, placement, target, device, language, placement_id)
        values (?, ?, ?, 'guest-weekly', 'menu', ?, 'phone', 'de', ?)
        """,
        at,
        companyId,
        name,
        target,
        placementId);
  }

  private static String unzip(byte[] bytes) {
    StringBuilder out = new StringBuilder();
    try (ZipInputStream zip = new ZipInputStream(new java.io.ByteArrayInputStream(bytes))) {
      ZipEntry entry;
      while ((entry = zip.getNextEntry()) != null) {
        if (entry.getName().endsWith(".xml")) {
          out.append(new String(zip.readAllBytes(), StandardCharsets.UTF_8));
        }
      }
    } catch (Exception ex) {
      throw new IllegalStateException(ex);
    }
    return out.toString();
  }
}
