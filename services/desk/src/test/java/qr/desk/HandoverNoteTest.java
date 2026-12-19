package qr.desk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
      "spring.datasource.url=jdbc:h2:mem:desk-handover;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class HandoverNoteTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String HOME = "alpha-bistro";
  private static final String OTHER = "beta-bakery";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private InboxStore inbox;
  @Autowired private HandoverStore handovers;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  @BeforeEach
  void seed() {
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
          """
          insert into memberships (account_id, organization_id, location_id, role)
          values (?, ?, ?, 'staff')
          """,
          staffId,
          organizationId,
          locationId);
    }
    when(catalog.findBySlug(org.mockito.ArgumentMatchers.anyString()))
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
    when(analytics.assistRequests(HOME))
        .thenReturn(List.of(Map.of("id", "reqhelp00000048", "kind", "help", "placementId", "bbbbbbbbbbbb")));
    when(analytics.assistRequests(OTHER)).thenReturn(List.of());
  }

  @Test
  void staffNoteIsAuditedAndHiddenFromAnotherLocation() throws Exception {
    MockHttpSession staff = signIn("staff@example.test", "staff-password-1");
    MvcResult page =
        mockMvc
            .perform(get("/manage/handover").param("slug", HOME).session(staff))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("reqhelp00000048")))
            .andReturn();
    String csrf = csrf(page.getResponse().getContentAsString());
    mockMvc
        .perform(
            post("/manage/handover")
                .session(staff)
                .param("csrf", csrf)
                .param("slug", HOME)
                .param("category", "stock")
                .param("responsibility", "Next shift")
                .param("body", "Milk is low")
                .param("requestId", "reqhelp00000048"))
        .andExpect(status().isSeeOther());

    assertEquals(1, handovers.list(HOME).size());
    assertEquals("Milk is low", handovers.list(HOME).getFirst().body());
    assertEquals("reqhelp00000048", handovers.list(HOME).getFirst().requestId());
    assertEquals(1, handovers.auditCount(HOME));
    assertEquals(1, inbox.count(HOME));

    MockHttpSession other = signIn("beta@example.test", "beta-password-1");
    mockMvc.perform(get("/manage/handover").param("slug", HOME).session(other)).andExpect(status().isForbidden());
    mockMvc
        .perform(get("/manage/handover").param("slug", OTHER).session(other))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Milk is low"))));
  }

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    matcher.find();
    return matcher.group(1);
  }

  private MockHttpSession signIn(String email, String password) throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    MvcResult loggedIn =
        mockMvc
            .perform(
                post("/manage/login")
                    .session(preLogin)
                    .param("csrf", csrf(loginPage.getResponse().getContentAsString()))
                    .param("email", email)
                    .param("password", password))
            .andExpect(status().isSeeOther())
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession(false);
  }
}
