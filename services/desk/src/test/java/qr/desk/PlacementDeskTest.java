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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.mock.web.MockHttpSession;

/** QR-35: a signed-in editor can create a placement; another location cannot pause it from this desk. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-placements;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class PlacementDeskTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String HOME = "alpha-bistro";
  private static final String OTHER = "beta-bakery";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;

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
    when(catalog.placements(HOME)).thenReturn(List.of());
    when(catalog.createPlacement(eq(HOME), eq("table"), eq("lunch"), eq("Table 1")))
        .thenReturn(
            new CatalogClient.Placement(
                "aabbccddeeff", HOME, HOME, "lunch", "Table 1", "/?brand=alpha-bistro&entry=menu&placement=aabbccddeeff", false, 1));
  }

  @Test
  void ownerCreatesOwnCodeAndCannotPauseAnotherLocation() throws Exception {
    MockHttpSession session = signIn("alpha@example.test", "alpha-password-1");
    MvcResult page =
        mockMvc.perform(get("/manage/placements").session(session).param("slug", HOME)).andExpect(status().isOk()).andReturn();
    String csrf = csrf(page.getResponse().getContentAsString());
    mockMvc
        .perform(
            post("/manage/placements")
                .session(session)
                .param("csrf", csrf)
                .param("slug", HOME)
                .param("kind", "table")
                .param("campaign", "lunch")
                .param("label", "Table 1"))
        .andExpect(status().isSeeOther())
        .andExpect(redirectedUrl("/manage/placements?slug=alpha-bistro&created=aabbccddeeff"));

    mockMvc
        .perform(
            post("/manage/placements/pause")
                .session(session)
                .param("csrf", csrf)
                .param("slug", OTHER)
                .param("id", "aabbccddeeff")
                .param("paused", "true"))
        .andExpect(status().isForbidden());
    verify(catalog, never()).pausePlacement(anyString(), anyString(), anyBoolean());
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
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession();
  }

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    if (!matcher.find()) throw new AssertionError("csrf token in HTML");
    return matcher.group(1);
  }
}
