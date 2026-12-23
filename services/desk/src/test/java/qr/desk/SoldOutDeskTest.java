package qr.desk;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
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

/** QR-39: staff can mark this location sold out and cannot change another location. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-sold-out;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class SoldOutDeskTest {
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
    when(catalog.liveMenu(HOME))
        .thenReturn(List.of(new CatalogClient.MenuItem("granola-joghurt", "Granola und Joghurt", true)));
    when(catalog.setAvailability(eq(HOME), eq("granola-joghurt"), eq(false), anyString())).thenReturn("");
  }

  @Test
  void staffMarksOwnItemAndCannotTouchAnotherLocation() throws Exception {
    MockHttpSession session = signIn("staff@example.test", "staff-password-1");
    MvcResult page =
        mockMvc
            .perform(get("/manage/availability").session(session).param("slug", HOME))
            .andExpect(status().isOk())
            .andReturn();
    String html = page.getResponse().getContentAsString();
    org.assertj.core.api.Assertions.assertThat(html).contains("Mark sold out");
    Matcher matcher = CSRF.matcher(html);
    org.assertj.core.api.Assertions.assertThat(matcher.find()).isTrue();
    mockMvc
        .perform(
            post("/manage/availability")
                .session(session)
                .param("csrf", matcher.group(1))
                .param("slug", HOME)
                .param("itemId", "granola-joghurt")
                .param("available", "false"))
        .andExpect(status().isSeeOther())
        .andExpect(redirectedUrl("/manage/availability?slug=alpha-bistro&saved=1"));
    verify(catalog).setAvailability(HOME, "granola-joghurt", false, "staff@example.test");

    mockMvc
        .perform(
            post("/manage/availability")
                .session(session)
                .param("csrf", matcher.group(1))
                .param("slug", OTHER)
                .param("itemId", "granola-joghurt")
                .param("available", "false"))
        .andExpect(status().isForbidden());
    verify(catalog, never()).setAvailability(eq(OTHER), anyString(), anyBoolean(), anyString());
  }

  private MockHttpSession signIn(String email, String password) throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    Matcher matcher = CSRF.matcher(loginPage.getResponse().getContentAsString());
    org.assertj.core.api.Assertions.assertThat(matcher.find()).isTrue();
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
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
