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

/** QR-28: price drafts stay unpublished, invalid amounts fail server-side. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-price-draft;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class PriceDraftTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String SLUG = "price-cafe";
  private static final String ORIGIN = "http://localhost";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  private final Map<String, BrandProfile> profiles = new ConcurrentHashMap<>();
  private final Map<String, Boolean> drafts = new ConcurrentHashMap<>();

  @BeforeEach
  void seed() {
    profiles.clear();
    drafts.clear();
    profiles.put(SLUG, sample("2,60 €"));
    if (accounts.findOwner(SLUG).isEmpty()) {
      accounts.insertOwner("price@example.test", auth.hash("price-password-1"), SLUG, "Price Café");
    }
    when(catalog.findBySlug(anyString()))
        .thenAnswer(
            invocation ->
                SLUG.equals(invocation.getArgument(0, String.class))
                    ? Optional.of(new Company(1, SLUG, "Price Café", "cafe", "Europe/Berlin", "de"))
                    : Optional.empty());
    when(catalog.profile(anyString())).thenAnswer(invocation -> profiles.get(invocation.getArgument(0, String.class)));
    when(catalog.hasDraft(anyString()))
        .thenAnswer(invocation -> Boolean.TRUE.equals(drafts.get(invocation.getArgument(0, String.class))));
    when(catalog.saveDraft(anyString(), any(BrandProfile.class), anyString()))
        .thenAnswer(
            invocation -> {
              profiles.put(invocation.getArgument(0, String.class), invocation.getArgument(1, BrandProfile.class));
              drafts.put(invocation.getArgument(0, String.class), true);
              return "";
            });
    when(catalog.saveProfile(anyString(), any(BrandProfile.class), anyString()))
        .thenAnswer(
            invocation -> {
              profiles.put(invocation.getArgument(0, String.class), invocation.getArgument(1, BrandProfile.class));
              drafts.put(invocation.getArgument(0, String.class), false);
              return "";
            });
  }

  @Test
  void pricesPageShowsPreviewAndDraftDoesNotPublish() throws Exception {
    MockHttpSession session = signIn();
    String html =
        mockMvc
            .perform(get("/manage/prices").session(session).param("slug", SLUG))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(html)
        .contains("Preview")
        .contains("Espresso")
        .contains("Save draft")
        .contains("Publish")
        .contains("/manage-prices.js");

    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf(html));
    form.add("slug", SLUG);
    form.add("revision", "1");
    form.add("itemPrice0", "3,10 €");
    mockMvc
        .perform(
            post("/manage/prices/draft")
                .session(session)
                .header("Origin", ORIGIN)
                .params(form))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/manage/prices?slug=" + SLUG + "&saved=draft"));

    verify(catalog).saveDraft(anyString(), any(BrandProfile.class), anyString());
    verify(catalog, never()).saveProfile(anyString(), any(BrandProfile.class), anyString());
    assertThat(profiles.get(SLUG).groups().get(0).items().get(0).price()).isEqualTo("3,10 €");
  }

  @Test
  void invalidAmountFailsServerSide() throws Exception {
    MockHttpSession session = signIn();
    String html =
        mockMvc
            .perform(get("/manage/prices").session(session).param("slug", SLUG))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf(html));
    form.add("slug", SLUG);
    form.add("revision", "1");
    form.add("itemPrice0", "free");
    String again =
        mockMvc
            .perform(post("/manage/prices").session(session).header("Origin", ORIGIN).params(form))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(again).contains("Enter a price such as");
    verify(catalog, never()).saveProfile(anyString(), any(BrandProfile.class), anyString());
    assertThat(profiles.get(SLUG).groups().get(0).items().get(0).price()).isEqualTo("2,60 €");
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
                    .param("email", "price@example.test")
                    .param("password", "price-password-1"))
            .andExpect(status().is3xxRedirection())
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession();
  }

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    assertThat(matcher.find()).isTrue();
    return matcher.group(1);
  }

  private static BrandProfile sample(String price) {
    return new BrandProfile(
        "Price Café",
        "A short place description for price draft coverage.",
        "Guests should read this about text on the public page.",
        "Sample Street 1",
        "10115",
        "Berlin",
        "Mitte",
        "+49 30 555555",
        List.of(),
        List.of(),
        List.of(new BrandProfile.MenuGroup("bar", "Bar", "", List.of(new BrandProfile.Dish("espresso", "Espresso", "", price)))),
        List.of(),
        List.of(),
        1L);
  }
}
