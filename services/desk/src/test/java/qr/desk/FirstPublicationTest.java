package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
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

/** QR-58: a fresh owner can preview, retry a failed publish, and keep booking links on https. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-first-publication;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class FirstPublicationTest {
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
  void ownerCanPreviewRejectBookingAndRetryAFailedPublish() throws Exception {
    MockHttpSession session = signIn();
    String setup =
        mockMvc
            .perform(get("/manage/setup").session(session).param("slug", SLUG))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(setup).contains("Preview the saved page").contains("Download QR cards").contains("First dashboard");

    String preview =
        mockMvc
            .perform(get("/manage/setup/preview").session(session).param("slug", SLUG))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(preview).contains("Hafen Cafe").contains("does not publish");

    MultiValueMap<String, String> badBooking = form(csrf(setup), "https://example.test/hafen");
    badBooking.set("booking", "http://book.example.test");
    String rejected =
        mockMvc
            .perform(post("/manage/setup").session(session).header("Origin", ORIGIN).params(badBooking))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(rejected).contains("Publish failed. Try again.").contains("https");

    doThrow(new BusinessService.ManageException("The page store is unavailable."))
        .when(catalog)
        .saveProfile(anyString(), any(BrandProfile.class), anyString());
    MultiValueMap<String, String> good = form(csrf(rejected), "https://example.test/hafen");
    good.set("booking", "https://book.example.test/hafen");
    String failed =
        mockMvc
            .perform(post("/manage/setup").session(session).header("Origin", ORIGIN).params(good))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(failed).contains("Publish failed. Try again.").contains("unavailable");

    when(catalog.saveProfile(anyString(), any(BrandProfile.class), anyString()))
        .thenAnswer(
            invocation -> {
              profiles.put(invocation.getArgument(0, String.class), invocation.getArgument(1, BrandProfile.class));
              return "";
            });
    mockMvc
        .perform(post("/manage/setup").session(session).header("Origin", ORIGIN).params(form(csrf(failed), "https://example.test/hafen")))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/manage/setup?slug=" + SLUG + "&saved=1"));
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
    form.add("groupId", "bar");
    form.add("groupTitle", "Bar");
    form.add("groupNote", "");
    form.add("itemId0", "espresso");
    form.add("itemName0", "Espresso");
    form.add("itemDetail0", "");
    form.add("itemPrice0", "2,60 €");
    form.add("linkLabel", "Website");
    form.add("linkHref", href);
    form.add("booking", "https://book.example.test/hafen");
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
