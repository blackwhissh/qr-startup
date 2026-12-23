package qr.desk;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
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

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-radar;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class RadarDeskTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String HOME = "alpha-bistro";
  private static final String OTHER = "beta-bakery";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;
  @Autowired private InboxStore inbox;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  private final AtomicBoolean soldOut = new AtomicBoolean(false);

  @BeforeEach
  void seed() {
    if (accounts.findOwner(HOME).isEmpty()) {
      accounts.insertOwner("alpha@example.test", auth.hash("alpha-password-1"), HOME, "Alpha Bistro");
    }
    if (accounts.findOwner(OTHER).isEmpty()) {
      accounts.insertOwner("beta@example.test", auth.hash("beta-password-1"), OTHER, "Beta Bakery");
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
    when(catalog.liveMenu(HOME))
        .thenAnswer(
            invocation ->
                List.of(new CatalogClient.MenuItem("granola", "Granola", !soldOut.get())));
    when(catalog.liveMenu(OTHER)).thenReturn(List.of());
    when(analytics.assistRequests(HOME)).thenReturn(List.of());
    when(analytics.assistRequests(OTHER)).thenReturn(List.of());
  }

  @Test
  void resolvingASourceClearsTheAlertAndAnEmptyLocationHasNone() throws Exception {
    MockHttpSession home = signIn("alpha@example.test", "alpha-password-1");
    mockMvc
        .perform(get("/manage/radar").param("slug", HOME).session(home))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("No alerts.")))
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("sales"))))
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("ranking"))));

    inbox.sync(
        HOME,
        List.of(Map.of("id", "reqradar0000001", "kind", "help", "placementId", "bbbbbbbbbbbb")),
        Instant.now());
    mockMvc
        .perform(get("/manage/radar").param("slug", HOME).session(home))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("Open request")))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("/manage/assist?slug=" + HOME)));

    inbox.resolve(HOME, "reqradar0000001");
    soldOut.set(true);
    mockMvc
        .perform(get("/manage/radar").param("slug", HOME).session(home))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Open request"))))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("Sold out")))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("Granola")));

    soldOut.set(false);
    mockMvc
        .perform(get("/manage/radar").param("slug", HOME).session(home))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("No alerts.")));

    MockHttpSession other = signIn("beta@example.test", "beta-password-1");
    mockMvc.perform(get("/manage/radar").param("slug", HOME).session(other)).andExpect(status().isForbidden());
    mockMvc
        .perform(get("/manage/radar").param("slug", OTHER).session(other))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("No alerts.")))
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Granola"))));
  }

  private MockHttpSession signIn(String email, String password) throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    Matcher matcher = CSRF.matcher(loginPage.getResponse().getContentAsString());
    matcher.find();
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
