package qr.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * QR-24: activity, dashboard, PDF and XLSX share tenant timezone/date bounds; review clicks stay
 * separate from synced reviews; placements never receive inferred published counts.
 */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:analytics-report-reconcile;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "internal.token=test-internal-token",
      "analytics.demo-fixtures=false",
      "analytics.google.access-token="
    })
@AutoConfigureMockMvc
class ReportReconcileTest {
  private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

  @Autowired private MockMvc mockMvc;
  @Autowired private CompanyRepository companies;
  @Autowired private AnalyticsService analytics;
  @Autowired private AnalyticsExportService exports;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void twoPlacementsAndOneReviewDoNotInferPlacement() {
    long companyId =
        companies.insert("reconcile-bistro", "Reconcile Bistro", "restaurant", "Europe/Berlin", "de");
    companies.markGoogleConnected(companyId, "acct-r", "loc-r");

    LocalDate day = LocalDate.now(BERLIN).minusDays(1);
    long noon = day.atTime(12, 0).atZone(BERLIN).toInstant().toEpochMilli();
    insertEvent(companyId, noon, "scan", "guest-a", "menu", "", "phone", "de");
    insertEvent(companyId, noon + 1_000, "click", "guest-a", "menu", "review", "phone", "de");
    insertEvent(companyId, noon + 2_000, "scan", "guest-b", "review", "", "phone", "de");
    insertEvent(companyId, noon + 3_000, "click", "guest-b", "review", "review", "phone", "de");
    insertReview(companyId, "rev-1", noon + 4_000, 5, "Great");

    AnalyticsService.ResultsResponse results =
        analytics.results("reconcile-bistro", 7, day, day);
    assertThat(results.timezone()).isEqualTo("Europe/Berlin");
    assertThat(results.from()).isEqualTo(day.toString());
    assertThat(results.to()).isEqualTo(day.toString());
    assertThat(results.reviewClicks()).isEqualTo(2);
    assertThat(results.published()).isEqualTo(1);
    assertThat(results.placements())
        .extracting(AnalyticsService.PlacementResult::key)
        .containsExactlyInAnyOrder("menu", "review");
    assertThat(results.placements()).allMatch(row -> row.reviewClicks() == 1);
    assertThat(results.placements().stream().mapToLong(AnalyticsService.PlacementResult::reviewClicks).sum())
        .isEqualTo(results.reviewClicks());
    assertThat(AnalyticsService.PlacementResult.class.getRecordComponents())
        .extracting(java.lang.reflect.RecordComponent::getName)
        .containsExactly("key", "label", "reviewClicks");

    AnalyticsService.DashboardResponse dashboard =
        analytics.dashboard("reconcile-bistro", 7, day, day, null, null, null);
    assertThat(dashboard.from()).isEqualTo(day.toString());
    assertThat(dashboard.to()).isEqualTo(day.toString());
    assertThat(kpi(dashboard, "reviewClicks")).isEqualTo(2.0);
    assertThat(dashboard.reviews().newReviews()).isEqualTo(1);

    AnalyticsService.ActivityResponse activity =
        analytics.activityPage("reconcile-bistro", 7, day, day, "all", 50);
    assertThat(activity.from()).isEqualTo(day.toString());
    assertThat(activity.to()).isEqualTo(day.toString());
    assertThat(activity.timezone()).isEqualTo("Europe/Berlin");
    assertThat(activity.items()).hasSize(4);

    String pdfText = exportText("reconcile-bistro", day, day, "pdf", "results,overview,activity");
    String xlsxText = exportText("reconcile-bistro", day, day, "xlsx", "results,overview,activity");
    for (String body : List.of(pdfText, xlsxText)) {
      assertThat(body).contains("Published reviews");
      assertThat(body).contains("Review clicks by placement");
      assertThat(body).contains("not assigned to a placement");
      assertThat(body).doesNotContain("Per 100 clicks");
      assertThat(body).contains(day.toString());
    }
  }

  @Test
  void emptyAndMidnightWindowsAgreeAcrossOutputs() {
    long emptyId =
        companies.insert("empty-reconcile", "Empty Reconcile", "restaurant", "Europe/Berlin", "de");
    companies.markGoogleConnected(emptyId, "acct-e", "loc-e");

    LocalDate today = LocalDate.now(BERLIN);
    LocalDate day = today.minusDays(2);

    AnalyticsService.DashboardResponse emptyDash =
        analytics.dashboard("empty-reconcile", 3, day, day, null, null, null);
    AnalyticsService.ResultsResponse emptyResults = analytics.results("empty-reconcile", 3, day, day);
    AnalyticsService.ActivityResponse emptyActivity =
        analytics.activityPage("empty-reconcile", 3, day, day, "all", 50);
    assertThat(kpi(emptyDash, "scans")).isZero();
    assertThat(kpi(emptyDash, "reviewClicks")).isZero();
    assertThat(emptyDash.reviews().newReviews()).isZero();
    assertThat(emptyResults.reviewClicks()).isZero();
    assertThat(emptyResults.published()).isZero();
    assertThat(emptyResults.placements()).allMatch(row -> row.reviewClicks() == 0);
    assertThat(emptyActivity.items()).isEmpty();
    assertThat(emptyDash.from()).isEqualTo(emptyResults.from()).isEqualTo(emptyActivity.from());
    assertThat(emptyDash.to()).isEqualTo(emptyResults.to()).isEqualTo(emptyActivity.to());

    String emptyPdf = exportText("empty-reconcile", day, day, "pdf", "overview,results,activity");
    String emptyXlsx = exportText("empty-reconcile", day, day, "xlsx", "overview,results,activity");
    assertThat(emptyPdf).contains(day.toString());
    assertThat(emptyXlsx).contains(day.toString());

    long midnightId =
        companies.insert("midnight-bistro", "Midnight Bistro", "restaurant", "Europe/Berlin", "de");
    companies.markGoogleConnected(midnightId, "acct-m", "loc-m");

    long onMidnight = day.atStartOfDay(BERLIN).toInstant().toEpochMilli();
    long lateScan = onMidnight - 2_000;
    long lateClick = onMidnight - 1_000;
    insertEvent(midnightId, lateScan, "scan", "late", "menu", "", "phone", "de");
    insertEvent(midnightId, lateClick, "click", "late", "menu", "review", "phone", "de");
    insertEvent(midnightId, onMidnight, "scan", "early", "review", "", "phone", "de");
    insertEvent(midnightId, onMidnight + 10, "click", "early", "review", "review", "phone", "de");
    insertReview(midnightId, "rev-midnight", onMidnight + 20, 4, "Morning");

    LocalDate previous = day.minusDays(1);
    AnalyticsService.ResultsResponse previousDay =
        analytics.results("midnight-bistro", 3, previous, previous);
    AnalyticsService.ResultsResponse onDay = analytics.results("midnight-bistro", 3, day, day);
    assertThat(previousDay.reviewClicks()).isEqualTo(1);
    assertThat(previousDay.published()).isZero();
    assertThat(onDay.reviewClicks()).isEqualTo(1);
    assertThat(onDay.published()).isEqualTo(1);

    AnalyticsService.DashboardResponse dashDay =
        analytics.dashboard("midnight-bistro", 3, day, day, null, null, null);
    AnalyticsService.ActivityResponse activityDay =
        analytics.activityPage("midnight-bistro", 3, day, day, "click", 50);
    assertThat(kpi(dashDay, "reviewClicks")).isEqualTo(1.0);
    assertThat(dashDay.reviews().newReviews()).isEqualTo(1);
    assertThat(activityDay.items()).hasSize(1);
    assertThat(activityDay.items().get(0).placement()).isEqualTo("review");
    assertThat(activityDay.from()).isEqualTo(dashDay.from()).isEqualTo(onDay.from());
    assertThat(activityDay.to()).isEqualTo(dashDay.to()).isEqualTo(onDay.to());

    String pdf = exportText("midnight-bistro", day, day, "pdf", "overview,results,activity");
    String xlsx = exportText("midnight-bistro", day, day, "xlsx", "overview,results,activity");
    assertThat(pdf).contains(day.toString());
    assertThat(xlsx).contains(day.toString());
    assertThat(pdf).contains("Receipt");
    assertThat(xlsx).contains("Receipt");
  }

  @Test
  void activityAppliesKindAndDatesBeforeLimit() {
    long companyId =
        companies.insert("activity-window", "Activity Window", "restaurant", "Europe/Berlin", "de");
    LocalDate day = LocalDate.now(BERLIN).minusDays(1);
    long base = day.atTime(10, 0).atZone(BERLIN).toInstant().toEpochMilli();
    insertEvent(companyId, base, "click", "keeper", "menu", "review", "phone", "de");
    for (int i = 1; i <= 220; i++) {
      insertEvent(companyId, base + i * 1_000L, "scan", "scan-" + i, "menu", "", "phone", "de");
    }

    AnalyticsService.ActivityResponse limited =
        analytics.activityPage("activity-window", 7, day, day, "click", 50);
    assertThat(limited.items()).hasSize(1);
    assertThat(limited.items().get(0).kind()).isEqualTo("click");
    assertThat(limited.items().get(0).target()).isEqualTo("review");

    LocalDate other = day.minusDays(3);
    assertThat(analytics.activityPage("activity-window", 7, other, other, "click", 50).items())
        .isEmpty();
  }

  @Test
  void exportHttpUsesSameWindowParams() throws Exception {
    long companyId =
        companies.insert("export-http", "Export Http", "restaurant", "Europe/Berlin", "de");
    LocalDate day = LocalDate.now(BERLIN).minusDays(1);
    long at = day.atTime(15, 0).atZone(BERLIN).toInstant().toEpochMilli();
    insertEvent(companyId, at, "scan", "g1", "menu", "", "phone", "de");

    MvcResult pdf =
        mockMvc
            .perform(
                get("/api/analytics/export")
                    .header("X-Internal-Token", "test-internal-token")
                    .param("company", "export-http")
                    .param("format", "pdf")
                    .param("sections", "overview,activity")
                    .param("from", day.toString())
                    .param("to", day.toString()))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(pdf.getResponse().getContentAsByteArray()).isNotEmpty();
    assertThat(new String(pdf.getResponse().getContentAsByteArray(), StandardCharsets.ISO_8859_1))
        .contains(day.toString());
  }

  private static double kpi(AnalyticsService.DashboardResponse dashboard, String id) {
    return dashboard.kpis().stream()
        .filter(card -> id.equals(card.id()))
        .mapToDouble(AnalyticsService.KpiCard::value)
        .findFirst()
        .orElseThrow();
  }

  private String exportText(String slug, LocalDate from, LocalDate to, String format, String sections) {
    AnalyticsExportService.File file =
        exports.export(slug, 7, format, sections, null, null, null, 0, "any", "any", "", "newest", "all", from, to);
    if ("pdf".equals(format)) {
      return new String(file.bytes(), StandardCharsets.ISO_8859_1);
    }
    return unzipStrings(file.bytes());
  }

  private static String unzipStrings(byte[] bytes) {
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

  private void insertEvent(
      long companyId,
      long at,
      String name,
      String actor,
      String placement,
      String target,
      String device,
      String language) {
    jdbc.update(
        """
        insert into events (occurred_at, company_id, name, actor, placement, target, device, language)
        values (?, ?, ?, ?, ?, ?, ?, ?)
        """,
        at,
        companyId,
        name,
        actor,
        placement,
        target,
        device,
        language);
  }

  private void insertReview(long companyId, String reviewId, long createdAt, int stars, String comment) {
    jdbc.update(
        """
        insert into reviews (
          company_id, review_id, reviewer_name, stars, comment, created_at, updated_at,
          reply_text, reply_updated_at, reply_state, source
        ) values (?, ?, ?, ?, ?, ?, ?, '', null, 'none', 'google')
        """,
        companyId,
        reviewId,
        "Guest",
        stars,
        comment,
        createdAt,
        createdAt);
  }
}
