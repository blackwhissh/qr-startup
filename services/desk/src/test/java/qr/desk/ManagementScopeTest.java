package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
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
import org.springframework.web.client.RestClient;

/**
 * QR-21: operator / anonymous / two owners against edit, export, review sync, and demo activity.
 * Missing and ambiguous company scope fail closed; only the operator reads demo logs.
 */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-scope;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class ManagementScopeTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String OWNER_A = "alpha-bistro";
  private static final String OWNER_B = "beta-bakery";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  private final Map<String, Company> companies = new ConcurrentHashMap<>();

  @BeforeEach
  void seed() {
    companies.clear();
    companies.put(OWNER_A, new Company(1, OWNER_A, "Alpha Bistro", "restaurant", "Europe/Berlin", "de"));
    companies.put(OWNER_B, new Company(2, OWNER_B, "Beta Bakery", "cafe", "Europe/Berlin", "de"));

    if (accounts.findOwner(OWNER_A).isEmpty()) {
      accounts.insertOwner("alpha@example.test", auth.hash("alpha-password-1"), OWNER_A, "Alpha Bistro");
    }
    if (accounts.findOwner(OWNER_B).isEmpty()) {
      accounts.insertOwner("beta@example.test", auth.hash("beta-password-1"), OWNER_B, "Beta Bakery");
    }

    when(catalog.findBySlug(anyString()))
        .thenAnswer(invocation -> Optional.ofNullable(companies.get(invocation.getArgument(0, String.class))));
    when(catalog.list()).thenAnswer(invocation -> List.copyOf(companies.values()));
    when(catalog.profile(anyString()))
        .thenReturn(
            new BrandProfile(
                "Alpha Bistro",
                "A short place description for regression coverage.",
                "Guests should read this about text on the public page.",
                "Sample Street 1",
                "10115",
                "Berlin",
                "Mitte",
                "+49 30 555555",
                List.of(),
                List.of(),
                List.of(
                    new BrandProfile.MenuGroup(
                        "menu",
                        "Menu",
                        "",
                        List.of(new BrandProfile.Dish("house-dish", "House dish", "Seasonal", "8,50 €")))),
                List.of(),
                List.of(),
                1L));
    when(analytics.companies())
        .thenReturn(
            List.of(
                new AnalyticsClient.CompanySummary(OWNER_A, "Alpha Bistro", "restaurant", "Europe/Berlin", false),
                new AnalyticsClient.CompanySummary(OWNER_B, "Beta Bakery", "cafe", "Europe/Berlin", false)));
    when(analytics.http()).thenReturn(RestClient.builder().baseUrl("http://127.0.0.1:9").build());
  }

  @Test
  void anonymousIsDeniedOnScopedRoutes() throws Exception {
    mockMvc.perform(get("/manage/edit").param("slug", OWNER_A)).andExpect(status().is3xxRedirection());
    mockMvc.perform(get("/api/analytics/dashboard").param("company", OWNER_A)).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/analytics/export").param("company", OWNER_A)).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/reviews").param("company", OWNER_A)).andExpect(status().isUnauthorized());
    mockMvc.perform(post("/api/reviews/sync").param("company", OWNER_A)).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/manage/demo-activity")).andExpect(status().is3xxRedirection());
    mockMvc.perform(get("/manage/demo-activity/data")).andExpect(status().is3xxRedirection());
  }

  @Test
  void ownerCannotReadForeignAnalyticsOrExport() throws Exception {
    MockHttpSession session = signIn("alpha@example.test", "alpha-password-1");

    mockMvc
        .perform(get("/api/analytics/dashboard").session(session).param("company", OWNER_B))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(get("/api/analytics/export").session(session).param("company", OWNER_B))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(get("/api/reviews").session(session).param("company", OWNER_B))
        .andExpect(status().isForbidden());
  }

  @Test
  void missingAndAmbiguousCompanyFailClosedForOwners() throws Exception {
    MockHttpSession session = signIn("alpha@example.test", "alpha-password-1");

    mockMvc.perform(get("/api/analytics/dashboard").session(session)).andExpect(status().isForbidden());
    mockMvc
        .perform(get("/api/analytics/dashboard").session(session).param("company", ""))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            get("/api/analytics/dashboard")
                .session(session)
                .param("company", OWNER_A)
                .param("company", OWNER_B))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(get("/api/analytics/dashboard").session(session).param("company", "NOT A SLUG"))
        .andExpect(status().isForbidden());
  }

  @Test
  void ownerCannotTriggerReviewSyncOrDemoLogs() throws Exception {
    MockHttpSession session = signIn("alpha@example.test", "alpha-password-1");

    mockMvc
        .perform(post("/api/reviews/sync").session(session).param("company", OWNER_A))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/manage/demo-activity").session(session)).andExpect(status().isForbidden());
    mockMvc.perform(get("/manage/demo-activity/data").session(session)).andExpect(status().isForbidden());
  }

  @Test
  void ownerCompaniesListIsScopedToOwnSlug() throws Exception {
    MockHttpSession session = signIn("alpha@example.test", "alpha-password-1");
    MvcResult result =
        mockMvc.perform(get("/api/companies").session(session)).andExpect(status().isOk()).andReturn();
    String body = result.getResponse().getContentAsString();
    assertThat(body).contains(OWNER_A);
    assertThat(body).doesNotContain(OWNER_B);
  }

  @Test
  void ownerCannotOpenForeignEdit() throws Exception {
    MockHttpSession session = signIn("alpha@example.test", "alpha-password-1");
    mockMvc
        .perform(get("/manage/edit").session(session).param("slug", OWNER_B))
        .andExpect(status().isForbidden());
  }

  @Test
  void operatorCanOpenDemoActivityAndAnyEdit() throws Exception {
    MockHttpSession session = signIn("operator@localhost", "test-manage-password");

    MvcResult demoPage =
        mockMvc.perform(get("/manage/demo-activity").session(session)).andExpect(status().isOk()).andReturn();
    assertThat(demoPage.getResponse().getContentAsString())
        .contains("do not count toward restaurant analytics");
    mockMvc
        .perform(get("/manage/edit").session(session).param("slug", OWNER_B))
        .andExpect(status().isOk());
    // Operator may call sync; filter must not 403. Unreachable analytics returns 502 from proxy.
    mockMvc
        .perform(post("/api/reviews/sync").session(session).param("company", OWNER_A))
        .andExpect(status().isBadGateway());
    verify(analytics, never()).delete(anyString());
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

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    assertThat(matcher.find()).as("csrf token in HTML").isTrue();
    return matcher.group(1);
  }
}
