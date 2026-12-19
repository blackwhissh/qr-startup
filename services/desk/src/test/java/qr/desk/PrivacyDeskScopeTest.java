package qr.desk;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** QR-26: desk export/purge is tenant-scoped and CSRF-protected. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-privacy;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class PrivacyDeskScopeTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String OWNER_A = "alpha-bistro";
  private static final String OWNER_B = "beta-bakery";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  @BeforeEach
  void seed() {
    if (accounts.findOwner(OWNER_A).isEmpty()) {
      accounts.insertOwner("alpha@example.test", auth.hash("alpha-password-1"), OWNER_A, "Alpha Bistro");
    }
    if (accounts.findOwner(OWNER_B).isEmpty()) {
      accounts.insertOwner("beta@example.test", auth.hash("beta-password-1"), OWNER_B, "Beta Bakery");
    }
    when(analytics.privacyExport(OWNER_A)).thenReturn(Map.of("slug", OWNER_A, "events", List.of()));
    when(analytics.privacyPurge(OWNER_A)).thenReturn(Map.of("slug", OWNER_A, "eventsDeleted", 1));
    when(catalog.profile(OWNER_A)).thenThrow(new BusinessService.ManageException("The page file could not be read."));
  }

  @Test
  void ownerExportsOwnTenantOnly() throws Exception {
    MockHttpSession session = signIn("alpha@example.test", "alpha-password-1");
    mockMvc
        .perform(get("/api/privacy/export").session(session).param("company", OWNER_A))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.company").value(OWNER_A));
    mockMvc
        .perform(get("/api/privacy/export").session(session).param("company", OWNER_B))
        .andExpect(status().isForbidden());
    verify(analytics, never()).privacyExport(OWNER_B);
  }

  @Test
  void purgeRequiresCsrfAndOwnTenant() throws Exception {
    MockHttpSession session = signIn("alpha@example.test", "alpha-password-1");
    mockMvc
        .perform(post("/api/privacy/purge").session(session).param("company", OWNER_A))
        .andExpect(status().isForbidden());
    String csrf = csrfFromManage(session);
    mockMvc
        .perform(post("/api/privacy/purge").session(session).param("company", OWNER_A).param("csrf", csrf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.eventsDeleted").value(1));
  }

  private MockHttpSession signIn(String email, String password) throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    String csrf = csrf(loginPage.getResponse().getContentAsString());
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    MvcResult loggedIn =
        mockMvc
            .perform(
                post("/manage/login")
                    .session(preLogin)
                    .param("csrf", csrf)
                    .param("email", email)
                    .param("password", password))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/manage"))
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession();
  }

  private String csrfFromManage(MockHttpSession session) throws Exception {
    MvcResult page = mockMvc.perform(get("/manage").session(session)).andExpect(status().isOk()).andReturn();
    return csrf(page.getResponse().getContentAsString());
  }

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    if (!matcher.find()) throw new AssertionError("csrf token in HTML");
    return matcher.group(1);
  }
}
