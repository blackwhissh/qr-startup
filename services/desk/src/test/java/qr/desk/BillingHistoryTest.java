package qr.desk;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-invoices;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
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
class BillingHistoryTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String HOME = "alpha-bistro";
  private static final String OTHER = "beta-bakery";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;
  @Autowired private EntitlementService entitlements;
  @Autowired private SubscriptionService subscriptions;
  @Autowired private JdbcTemplate jdbc;

  @MockitoBean private CatalogClient catalog;

  @BeforeEach
  void seed() throws Exception {
    if (accounts.findOwner(HOME).isEmpty()) {
      accounts.insertOwner("alpha@example.test", auth.hash("alpha-password-1"), HOME, "Alpha Bistro");
    }
    if (accounts.findOwner(OTHER).isEmpty()) {
      accounts.insertOwner("beta@example.test", auth.hash("beta-password-1"), OTHER, "Beta Bakery");
    }
    if (accounts.findByEmail("staff@example.test").isEmpty()) {
      jdbc.update(
          """
          insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
          values ('staff@example.test', ?, 'member', ?, 'Alpha Bistro', 1, 0, true)
          """,
          auth.hash("staff-password-1"),
          HOME);
      long staffId = accounts.findByEmail("staff@example.test").orElseThrow().id();
      long locationId = jdbc.queryForObject("select id from locations where slug = ?", Long.class, HOME);
      long organizationId =
          jdbc.queryForObject("select organization_id from locations where slug = ?", Long.class, HOME);
      jdbc.update(
          "insert into memberships (account_id, organization_id, location_id, role) values (?, ?, ?, 'staff')",
          staffId,
          organizationId,
          locationId);
    }
    entitlements.startTrialIfMissing(HOME);
    entitlements.startTrialIfMissing(OTHER);
    jdbc.update("delete from invoices");
    jdbc.update("delete from subscription_events");
    org.mockito.Mockito.when(catalog.findBySlug(org.mockito.ArgumentMatchers.anyString()))
        .thenAnswer(
            invocation -> {
              String slug = invocation.getArgument(0, String.class);
              if (HOME.equals(slug)) {
                return Optional.of(new Company(1, HOME, "Alpha Bistro", "restaurant", "Europe/Berlin", "de"));
              }
              if (OTHER.equals(slug)) {
                return Optional.of(new Company(2, OTHER, "Beta Bakery", "bakery", "Europe/Berlin", "de"));
              }
              return Optional.empty();
            });
    long now = Instant.now().toEpochMilli();
    send(fixture("billing/invoice-paid.json", "evt_paid_live", now));
    send(fixture("billing/invoice-failed.json", "evt_failed_live", now + 5));
  }

  @Test
  void invoiceTotalsMatchFixturesAndFailedPaymentStaysDistinct() throws Exception {
    MockHttpSession owner = signIn("alpha@example.test", "alpha-password-1");
    mockMvc
        .perform(get("/manage/billing").session(owner).param("slug", HOME))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("EUR 22.61")))
        .andExpect(content().string(Matchers.containsString("VAT EUR 3.61")))
        .andExpect(content().string(Matchers.containsString("EUR 19.00")))
        .andExpect(content().string(Matchers.containsString("Paid")))
        .andExpect(content().string(Matchers.containsString("Failed")));

    MockHttpSession other = signIn("beta@example.test", "beta-password-1");
    mockMvc
        .perform(get("/manage/billing").session(other).param("slug", HOME))
        .andExpect(status().isForbidden());

    MockHttpSession staff = signIn("staff@example.test", "staff-password-1");
    mockMvc
        .perform(get("/manage/billing").session(staff).param("slug", HOME))
        .andExpect(status().isForbidden());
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
