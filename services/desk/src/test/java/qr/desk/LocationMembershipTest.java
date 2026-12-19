package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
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
import org.springframework.web.client.RestClient;

/** QR-32: legacy owners keep access; staff cannot edit, export, bill, or open another site. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-membership;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class LocationMembershipTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String HOME = "alpha-bistro";
  private static final String OTHER = "beta-bakery";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private AccessPolicy access;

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
      long locationId =
          jdbc.queryForObject("select id from locations where slug = ?", Long.class, HOME);
      long organizationId =
          jdbc.queryForObject("select organization_id from locations where slug = ?", Long.class, HOME);
      jdbc.update(
          """
          insert into memberships (account_id, organization_id, location_id, role)
          values (?, ?, ?, 'staff')
          """,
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
              if (OTHER.equals(slug)) {
                return Optional.of(new Company(2, OTHER, "Beta Bakery", "cafe", "Europe/Berlin", "de"));
              }
              return Optional.empty();
            });
    when(catalog.list())
        .thenReturn(
            List.of(
                new Company(1, HOME, "Alpha Bistro", "restaurant", "Europe/Berlin", "de"),
                new Company(2, OTHER, "Beta Bakery", "cafe", "Europe/Berlin", "de")));
    when(catalog.profile(anyString()))
        .thenReturn(
            new BrandProfile(
                "Alpha Bistro",
                "A short place description for membership coverage.",
                "About",
                "Street 1",
                "10115",
                "Berlin",
                "Mitte",
                "+49 30 555555",
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                1L));
    when(analytics.companies())
        .thenReturn(
            List.of(
                new AnalyticsClient.CompanySummary(HOME, "Alpha Bistro", "restaurant", "Europe/Berlin", false),
                new AnalyticsClient.CompanySummary(OTHER, "Beta Bakery", "cafe", "Europe/Berlin", false)));
    when(analytics.http()).thenReturn(RestClient.builder().baseUrl("http://127.0.0.1:9").build());
  }

  @Test
  void legacyOwnerKeepsEditAndExport() throws Exception {
    Account owner = accounts.findOwner(HOME).orElseThrow();
    assertThat(access.allows(owner, HOME, AccessPolicy.Capability.EDIT)).isTrue();
    assertThat(access.allows(owner, HOME, AccessPolicy.Capability.EXPORT)).isTrue();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from memberships where account_id = ? and role = 'owner'",
                Integer.class,
                owner.id()))
        .isEqualTo(1);

    MockHttpSession session = signIn("alpha@example.test", "alpha-password-1");
    mockMvc.perform(get("/manage/edit").session(session).param("slug", HOME)).andExpect(status().isOk());
    mockMvc
        .perform(get("/api/analytics/export").session(session).param("company", HOME))
        .andExpect(status().isBadGateway());
    mockMvc.perform(get("/manage/billing").session(session)).andExpect(status().isNotFound());
  }

  @Test
  void staffCanViewOwnAnalyticsAndNothingElse() throws Exception {
    MockHttpSession session = signIn("staff@example.test", "staff-password-1");
    mockMvc
        .perform(get("/api/analytics/dashboard").session(session).param("company", HOME))
        .andExpect(status().isBadGateway());
    mockMvc.perform(get("/manage/edit").session(session).param("slug", HOME)).andExpect(status().isForbidden());
    mockMvc.perform(get("/manage/availability").session(session).param("slug", HOME)).andExpect(status().isOk());
    mockMvc.perform(get("/manage/availability").session(session).param("slug", OTHER)).andExpect(status().isForbidden());
    mockMvc
        .perform(get("/api/analytics/export").session(session).param("company", HOME))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(get("/api/privacy/export").session(session).param("company", HOME))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/manage/billing").session(session).param("slug", HOME)).andExpect(status().isForbidden());
    mockMvc
        .perform(get("/api/analytics/dashboard").session(session).param("company", OTHER))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/reviews/sync").session(session).param("company", HOME))
        .andExpect(status().isForbidden());
  }

  private MockHttpSession signIn(String email, String password) throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    String csrf = csrf(loginPage.getResponse().getContentAsString());
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    MvcResult loggedIn =
        mockMvc
            .perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/manage/login")
                    .session(preLogin)
                    .param("csrf", csrf)
                    .param("email", email)
                    .param("password", password))
            .andExpect(status().is3xxRedirection())
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession();
  }

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    assertThat(matcher.find()).as("csrf token in HTML").isTrue();
    return matcher.group(1);
  }
}
