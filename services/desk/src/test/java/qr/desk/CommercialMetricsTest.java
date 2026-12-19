package qr.desk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-metrics;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9",
      "karte.billing.webhook-secret=test-billing-webhook"
    })
@AutoConfigureMockMvc
class CommercialMetricsTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;
  @Autowired private EntitlementService entitlements;
  @Autowired private SubscriptionService subscriptions;
  @Autowired private CommercialMetrics metrics;
  @Autowired private JdbcTemplate jdbc;

  @BeforeEach
  void seed() throws Exception {
    owner("alpha-bistro", "alpha@example.test", "Alpha Bistro");
    owner("beta-bakery", "beta@example.test", "Beta Bakery");
    owner("cafe", "cafe@example.test", "Linden");
    jdbc.update("delete from invoices");
    jdbc.update("delete from subscription_events");
    long now = Instant.now().toEpochMilli();
    send(fixture("billing/metrics-monthly.json", "evt_m_monthly", now));
    send(fixture("billing/metrics-annual.json", "evt_m_annual", now + 1));
    send(fixture("billing/metrics-renewal.json", "evt_m_renewal", now + 2));
    send(fixture("billing/metrics-renewal.json", "evt_m_renewal", now + 2));
    send(fixture("billing/metrics-demo.json", "evt_m_demo", now + 3));
  }

  @Test
  void monthlyAndAnnualFixturesReconcileAndDemoIsExcluded() throws Exception {
    CommercialMetrics.Report report = metrics.report(null);
    assertEquals(2, report.payingAccounts());
    assertEquals(1, report.renewals());
    assertEquals(4522L, report.revenueByCurrency().get("EUR"));
    assertEquals(12000L, report.revenueByCurrency().get("GEL"));
    assertEquals(2261L, report.mrrByCurrency().get("EUR"));
    assertEquals(1000L, report.mrrByCurrency().get("GEL"));
    assertEquals(27132L, report.arrByCurrency().get("EUR"));
    assertEquals(12000L, report.arrByCurrency().get("GEL"));
    assertEquals("unknown", report.acquisitionCost());
    assertEquals("1500", metrics.report(1500L).acquisitionCost());

    MockHttpSession operator = signIn("operator@localhost", "test-manage-password");
    mockMvc
        .perform(get("/manage/metrics").session(operator))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("EUR 45.22")))
        .andExpect(content().string(Matchers.containsString("GEL 120.00")))
        .andExpect(content().string(Matchers.containsString("unknown")))
        .andExpect(content().string(Matchers.not(Matchers.containsString("EUR 99.00"))));

    MockHttpSession owner = signIn("alpha@example.test", "alpha-password-1");
    mockMvc.perform(get("/manage/metrics").session(owner)).andExpect(status().isForbidden());
  }

  private void owner(String slug, String email, String name) {
    if (accounts.findOwner(slug).isEmpty()) {
      accounts.insertOwner(email, auth.hash(slug.equals("alpha-bistro") ? "alpha-password-1" : "owner-password-1"), slug, name);
    }
    entitlements.startTrialIfMissing(slug);
  }

  private void send(String body) throws Exception {
    mockMvc
        .perform(
            post("/api/billing/webhook")
                .contentType("application/json")
                .header("X-Karte-Signature", subscriptions.sign(body))
                .content(body))
        .andExpect(status().isOk());
  }

  private static String fixture(String path, String id, long occurredAt) throws Exception {
    String raw = new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8).trim();
    return raw.replaceAll("\"id\":\"[^\"]+\"", "\"id\":\"" + id + "\"")
        .replaceAll("\"occurredAt\":[0-9]+", "\"occurredAt\":" + occurredAt);
  }

  private MockHttpSession signIn(String email, String password) throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    Matcher matcher = CSRF.matcher(loginPage.getResponse().getContentAsString());
    matcher.find();
    MvcResult loggedIn =
        mockMvc
            .perform(
                post("/manage/login")
                    .session(preLogin)
                    .param("csrf", matcher.group(1))
                    .param("email", email)
                    .param("password", password))
            .andExpect(status().isSeeOther())
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession(false);
  }
}
