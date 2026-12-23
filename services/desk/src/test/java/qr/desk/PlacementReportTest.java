package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** QR-38: staff can compare this location; zero opens show no rate; clicks stay clicks. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-placement-report;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class PlacementReportTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String HOME = "alpha-bistro";
  private static final String OTHER = "beta-bakery";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;
  @Autowired private JdbcTemplate jdbc;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  @BeforeEach
  void seed() {
    if (accounts.findOwner(HOME).isEmpty()) {
      accounts.insertOwner("alpha@example.test", auth.hash("alpha-password-1"), HOME, "Alpha Bistro");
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
    when(catalog.findBySlug(anyString()))
        .thenAnswer(
            invocation -> {
              String slug = invocation.getArgument(0, String.class);
              if (HOME.equals(slug)) {
                return Optional.of(new Company(1, HOME, "Alpha Bistro", "restaurant", "Europe/Berlin", "de"));
              }
              return Optional.empty();
            });
    Map<String, Object> bill = new LinkedHashMap<>();
    bill.put("label", "Bill");
    bill.put("campaign", "lunch");
    bill.put("placementId", "bbbbbbbbbbbb");
    bill.put("opens", 0);
    bill.put("actions", 1);
    bill.put("actionRate", null);
    Map<String, Object> report = new LinkedHashMap<>();
    report.put("opens", 0);
    report.put("actions", 1);
    report.put("actionRate", null);
    report.put("rawEvents", 1);
    report.put("rows", List.of(bill));
    when(analytics.placementCompare(eq(HOME), anyInt(), anyString(), anyString(), anyString(), anyString()))
        .thenReturn(report);
  }

  @Test
  void zeroOpensShowNoRateAndAnotherLocationIsRejected() throws Exception {
    MockHttpSession session = signIn("staff@example.test", "staff-password-1");
    MvcResult page =
        mockMvc
            .perform(get("/manage/placements/report").session(session).param("slug", HOME))
            .andExpect(status().isOk())
            .andReturn();
    String html = page.getResponse().getContentAsString();
    assertThat(html).contains("Keine Rate");
    assertThat(html).contains("An action is not a purchase or a posted review.");
    assertThat(html).contains("<th>Opens</th>");
    assertThat(html).contains("<th>Actions</th>");
    assertThat(html).doesNotContain("<th>Purchase</th>");
    assertThat(html).doesNotContain("<th>Posted review</th>");

    mockMvc
        .perform(get("/manage/placements/report").session(session).param("slug", OTHER))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(get("/manage/placements").session(session).param("slug", HOME))
        .andExpect(status().isForbidden());
  }

  private MockHttpSession signIn(String email, String password) throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    Matcher matcher = CSRF.matcher(loginPage.getResponse().getContentAsString());
    assertThat(matcher.find()).isTrue();
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    MvcResult loggedIn =
        mockMvc
            .perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/manage/login")
                    .session(preLogin)
                    .param("csrf", matcher.group(1))
                    .param("email", email)
                    .param("password", password))
            .andExpect(status().isSeeOther())
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession(false);
  }
}
