package qr.desk;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-assist;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class AssistDeskTest {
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
    when(analytics.assistRequests(HOME))
        .thenReturn(List.of(Map.of("id", "reqhelp00000001", "kind", "help", "placementId", "aaaaaaaaaaaa")));
  }

  @Test
  void staffSeeOwnRequestsAndNotAnotherLocation() throws Exception {
    MockHttpSession session = login("staff@example.test", "staff-password-1");
    mockMvc
        .perform(get("/manage/assist").param("slug", HOME).session(session))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("help")))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("aaaaaaaaaaaa")));
    mockMvc
        .perform(get("/manage/assist").param("slug", OTHER).session(session))
        .andExpect(status().isForbidden());
  }

  private MockHttpSession login(String email, String password) throws Exception {
    MvcResult page = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    Matcher matcher = CSRF.matcher(page.getResponse().getContentAsString());
    matcher.find();
    MockHttpSession preLogin = (MockHttpSession) page.getRequest().getSession(true);
    MvcResult signedIn =
        mockMvc
            .perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/manage/login")
                    .session(preLogin)
                    .param("csrf", matcher.group(1))
                    .param("email", email)
                    .param("password", password))
            .andExpect(status().isSeeOther())
            .andReturn();
    return (MockHttpSession) signedIn.getRequest().getSession(false);
  }
}
