package qr.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** QR-26: tenant export/purge isolation and retention expiry. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:analytics-privacy;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "internal.token=test-internal-token",
      "analytics.privacy.event-retention-days=90",
      "analytics.privacy.demo-retention-days=30"
    })
@AutoConfigureMockMvc
class PrivacyLimitsTest {
  private static final String TOKEN = "test-internal-token";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private CompanyRepository companies;
  @Autowired private EventStore events;
  @Autowired private PrivacyService privacy;

  @BeforeEach
  void seedTwoTenants() {
    if (companies.findBySlug("alpha-bistro").isEmpty()) {
      jdbc.update(
          "insert into companies (slug, name, category, timezone, locale) values (?,?,?,?,?)",
          "alpha-bistro",
          "Alpha Bistro",
          "restaurant",
          "Europe/Berlin",
          "de");
    }
    if (companies.findBySlug("beta-bakery").isEmpty()) {
      jdbc.update(
          "insert into companies (slug, name, category, timezone, locale) values (?,?,?,?,?)",
          "beta-bakery",
          "Beta Bakery",
          "cafe",
          "Europe/Berlin",
          "de");
    }
    Company alpha = companies.findBySlug("alpha-bistro").orElseThrow();
    Company beta = companies.findBySlug("beta-bakery").orElseThrow();
    events.deleteByCompany(alpha.id());
    events.deleteByCompany(beta.id());
    events.save(
        alpha.id(),
        new EventStore.IncomingEvent("alpha-bistro", "menu", "scan", "", "de", "phone", "visitor-alpha", ""),
        Instant.now());
    events.save(
        beta.id(),
        new EventStore.IncomingEvent("beta-bakery", "menu", "scan", "", "de", "phone", "visitor-beta", ""),
        Instant.now());
  }

  @Test
  void exportAndPurgeStayInsideOneTenant() throws Exception {
    mockMvc
        .perform(get("/internal/privacy/export").param("company", "alpha-bistro").header("X-Internal-Token", TOKEN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.slug").value("alpha-bistro"))
        .andExpect(jsonPath("$.events.length()").value(1))
        .andExpect(jsonPath("$.events[0].visitor").value("visitor-alpha"));

    mockMvc
        .perform(post("/internal/privacy/purge").param("company", "alpha-bistro").header("X-Internal-Token", TOKEN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.eventsDeleted").value(1));

    assertThat(privacy.eventCount("alpha-bistro")).isZero();
    assertThat(privacy.eventCount("beta-bakery")).isEqualTo(1);

    mockMvc
        .perform(get("/internal/privacy/export").param("company", "beta-bakery").header("X-Internal-Token", TOKEN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.events[0].visitor").value("visitor-beta"));
  }

  @Test
  void expiredEventsDisappear() {
    Company alpha = companies.findBySlug("alpha-bistro").orElseThrow();
    events.save(
        alpha.id(),
        new EventStore.IncomingEvent("alpha-bistro", "menu", "scan", "", "de", "phone", "visitor-old", ""),
        Instant.now().minus(120, ChronoUnit.DAYS));
    jdbc.update(
        "insert into demo_events (run_id, sequence_no, observed_at, step_no, action, language) values (?,?,?,?,?,?)",
        "643fd502-14dc-4682-a9cb-0935506421aa",
        1,
        Instant.now().minus(40, ChronoUnit.DAYS).toEpochMilli(),
        1,
        "enter",
        "en");

    privacy.expire();

    Integer fresh =
        jdbc.queryForObject(
            "select count(*) from events where company_id = ? and actor = ?",
            Integer.class,
            alpha.id(),
            "visitor-alpha");
    Integer stale =
        jdbc.queryForObject(
            "select count(*) from events where actor = ?", Integer.class, "visitor-old");
    Integer demo = jdbc.queryForObject("select count(*) from demo_events", Integer.class);
    assertThat(fresh).isEqualTo(1);
    assertThat(stale).isZero();
    assertThat(demo).isZero();
  }

  @Test
  void privacyRoutesRequireInternalToken() throws Exception {
    mockMvc.perform(get("/internal/privacy/export").param("company", "alpha-bistro")).andExpect(status().isUnauthorized());
  }
}
