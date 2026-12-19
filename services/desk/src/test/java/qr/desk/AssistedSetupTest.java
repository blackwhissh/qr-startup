package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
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
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** QR-29: guided first publication rejects invalid contact links and can publish a menu. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-assisted-setup;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class AssistedSetupTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String SLUG = "hafen-cafe";
  private static final String ORIGIN = "http://localhost";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  private final Map<String, BrandProfile> profiles = new ConcurrentHashMap<>();

  @BeforeEach
  void seed() {
    profiles.clear();
    profiles.put(SLUG, sample());
    if (accounts.findOwner(SLUG).isEmpty()) {
      accounts.insertOwner("hafen@example.test", auth.hash("hafen-password-1"), SLUG, "Hafen Cafe");
    }
    when(catalog.findBySlug(anyString()))
        .thenAnswer(
            invocation ->
                SLUG.equals(invocation.getArgument(0, String.class))
                    ? Optional.of(new Company(2, SLUG, "Hafen Cafe", "cafe", "Europe/Berlin", "de"))
                    : Optional.empty());
    when(catalog.profile(anyString())).thenAnswer(invocation -> profiles.get(invocation.getArgument(0, String.class)));
    when(catalog.saveProfile(anyString(), any(BrandProfile.class), anyString()))
        .thenAnswer(
            invocation -> {
              profiles.put(invocation.getArgument(0, String.class), invocation.getArgument(1, BrandProfile.class));
              return "";
            });
  }

  @Test
  void setupPageGuidesFirstPublication() throws Exception {
    MockHttpSession session = signIn();
    String html =
        mockMvc
            .perform(get("/manage/setup").session(session).param("slug", SLUG))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(html)
        .contains("First publication")
        .contains("Opening hours")
        .contains("Euro")
        .contains("Download QR cards")
        .contains("Publish first menu");
  }

  @Test
  void invalidContactLinkFailsAndValidMenuPublishes() throws Exception {
    MockHttpSession session = signIn();
    String html =
        mockMvc
            .perform(get("/manage/setup").session(session).param("slug", SLUG))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

    MultiValueMap<String, String> bad = form(csrf(html), "http://example.test/hafen");
    String again =
        mockMvc
            .perform(post("/manage/setup").session(session).header("Origin", ORIGIN).params(bad))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(again).contains("https");
    verify(catalog, never()).saveProfile(anyString(), any(BrandProfile.class), anyString());

    MultiValueMap<String, String> good = form(csrf(again), "https://example.test/hafen");
    mockMvc
        .perform(post("/manage/setup").session(session).header("Origin", ORIGIN).params(good))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/manage/setup?slug=" + SLUG + "&saved=1"));
    verify(catalog).saveProfile(anyString(), any(BrandProfile.class), anyString());
    assertThat(profiles.get(SLUG).groups().get(0).items().get(0).name()).isEqualTo("Espresso");
  }

  private MultiValueMap<String, String> form(String csrf, String href) {
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf);
    form.add("slug", SLUG);
    form.add("revision", "1");
    form.add("name", "Hafen Cafe");
    form.add("description", "A small cafe for guests who want coffee and a short lunch.");
    form.add("about", "Coffee in the morning and a short lunch for guests nearby.");
    form.add("street", "Chavchavadze 4");
    form.add("postalCode", "");
    form.add("city", "Gori");
    form.add("place", "Gori");
    form.add("phone", "+995 555 111 222");
    form.add("currency", "EUR");
    form.add("hourLabel", "Mo–Fr");
    form.add("hourOpen", "08:00");
    form.add("hourClose", "18:00");
    form.add("days0", "1");
    form.add("days0", "2");
    form.add("days0", "3");
    form.add("days0", "4");
    form.add("days0", "5");
    form.add("groupId", "bar");
    form.add("groupTitle", "Bar");
    form.add("groupNote", "");
    form.add("itemId0", "espresso");
    form.add("itemName0", "Espresso");
    form.add("itemDetail0", "");
    form.add("itemPrice0", "2,60 €");
    form.add("linkLabel", "Website");
    form.add("linkHref", href);
    return form;
  }

  private MockHttpSession signIn() throws Exception {
    var loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    String login = loginPage.getResponse().getContentAsString();
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    var loggedIn =
        mockMvc
            .perform(
                post("/manage/login")
                    .session(preLogin)
                    .header("Origin", ORIGIN)
                    .param("csrf", csrf(login))
                    .param("email", "hafen@example.test")
                    .param("password", "hafen-password-1"))
            .andExpect(status().is3xxRedirection())
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession();
  }

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    assertThat(matcher.find()).isTrue();
    return matcher.group(1);
  }

  private static BrandProfile sample() {
    return new BrandProfile(
        "Hafen Cafe",
        "A small cafe for guests who want coffee and a short lunch.",
        "Coffee in the morning and a short lunch for guests nearby.",
        "Chavchavadze 4",
        "",
        "Gori",
        "Gori",
        "+995 555 111 222",
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        1L);
  }
}
