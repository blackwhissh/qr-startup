package qr.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * QR-23: live startup and empty review sync must not fabricate restaurant visits/reviews. Demo
 * observation stays in {@code demo_events}; retries count once.
 */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:analytics-demo-isolation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "internal.token=test-internal-token",
      "analytics.demo-fixtures=false",
      "analytics.google.access-token="
    })
@AutoConfigureMockMvc
class DemoIsolationTest {
  private static final String RUN = "643fd502-14dc-4682-a9cb-0935506421aa";

  @Autowired private MockMvc mockMvc;
  @Autowired private ApplicationContext context;
  @Autowired private CompanyRepository companies;
  @Autowired private ReviewStore reviews;
  @Autowired private ReviewService reviewService;
  @Autowired private ReviewSyncService reviewSync;
  @Autowired private AnalyticsService analytics;
  @Autowired private SchemaMigrator schemaMigrator;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private ApplicationArguments applicationArguments;

  @Test
  void emptyRestaurantStaysZeroAcrossRestartsAndEightStepReplay() throws Exception {
    assertThat(context.getBeanNamesForType(VisitSeeder.class)).isEmpty();

    long companyId =
        companies.insert("empty-bistro", "Empty Bistro", "restaurant", "Europe/Berlin", "de");
    companies.markGoogleConnected(companyId, "acct-live", "loc-live");

    // Two startup-style passes (schema seed / fixture path) must not invent restaurant rows.
    schemaMigrator.run(applicationArguments);
    schemaMigrator.run(applicationArguments);

    assertThat(eventCount(companyId)).isZero();
    assertThat(reviews.count(companyId)).isZero();

    reviewService.page("empty-bistro", 28, 0, "any", "any", "", "newest");
    analytics.results("empty-bistro", 28);
    assertThat(reviews.count(companyId)).isZero();
    assertThat(eventCount(companyId)).isZero();

    ReviewSyncService.SyncResult sync = reviewSync.sync("empty-bistro");
    assertThat(sync.ok()).isFalse();
    assertThat(sync.fixture()).isFalse();
    assertThat(sync.message()).containsIgnoringCase("reconnect");
    assertThat(reviews.count(companyId)).isZero();

    postDemo(1, 1, "enter");
    postDemo(1, 1, "enter"); // retry — still one row
    postDemo(2, 2, "next");
    postDemo(3, 3, "table-scan");
    postDemo(4, 4, "next");
    postDemo(5, 5, "bill-scan");
    postDemo(6, 6, "open-review");
    postDemo(7, 7, "submit-review");
    postDemo(8, 8, "overview");

    mockMvc
        .perform(get("/internal/demo/report").header("X-Internal-Token", "test-internal-token"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.visits").value(1))
        .andExpect(jsonPath("$.reach[7].step").value(8))
        .andExpect(jsonPath("$.reach[7].visits").value(1))
        .andExpect(jsonPath("$.log.length()").value(8));

    assertThat(eventCount(companyId)).isZero();
    assertThat(reviews.count(companyId)).isZero();
    assertThat(demoEventCount()).isEqualTo(8);
  }

  private void postDemo(int seq, int step, String action) throws Exception {
    String body =
        """
        {"run":"%s","seq":%d,"step":%d,"action":"%s","lang":"en"}
        """
            .formatted(RUN, seq, step, action);
    mockMvc
        .perform(post("/api/demo/events").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isNoContent());
  }

  private int eventCount(long companyId) {
    Integer count =
        jdbc.queryForObject("select count(*) from events where company_id = ?", Integer.class, companyId);
    return count == null ? 0 : count;
  }

  private int demoEventCount() {
    Integer count = jdbc.queryForObject("select count(*) from demo_events", Integer.class);
    return count == null ? 0 : count;
  }
}
