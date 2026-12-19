package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.core.env.Environment;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/**
 * QR-22: foreign-origin and logged-out replays fail; legitimate edits succeed; failed logins
 * throttle; login rotates the session; production can mark the session cookie Secure.
 */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-write-protection;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9",
      "MANAGE_COOKIE_SECURE=true"
    })
@AutoConfigureMockMvc
class ManageWriteProtectionTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String SLUG = "write-guard-cafe";
  private static final String PRICE = "4,50 €";
  private static final String PRICE_NEW = "5,00 €";
  private static final String ORIGIN = "http://localhost";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;
  @Autowired private Environment environment;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  private final Map<String, Company> companies = new ConcurrentHashMap<>();
  private final Map<String, BrandProfile> profiles = new ConcurrentHashMap<>();

  @BeforeEach
  void seedOwner() {
    companies.clear();
    profiles.clear();
    companies.put(SLUG, new Company(1, SLUG, "Write Guard Café", "cafe", "Europe/Berlin", "de"));
    profiles.put(SLUG, sampleProfile("Write Guard Café", PRICE));

    if (accounts.findOwner(SLUG).isEmpty()) {
      accounts.insertOwner("writer@example.test", auth.hash("writer-password-1"), SLUG, "Write Guard Café");
    }

    when(catalog.findBySlug(anyString()))
        .thenAnswer(invocation -> Optional.ofNullable(companies.get(invocation.getArgument(0, String.class))));
    when(catalog.profile(anyString()))
        .thenAnswer(
            invocation -> {
              BrandProfile profile = profiles.get(invocation.getArgument(0, String.class));
              if (profile == null) {
                throw new BusinessService.ManageException("The page file could not be read.");
              }
              return profile;
            });
    when(catalog.saveProfile(anyString(), any(BrandProfile.class), anyString()))
        .thenAnswer(
            invocation -> {
              String slug = invocation.getArgument(0, String.class);
              BrandProfile profile = invocation.getArgument(1, BrandProfile.class);
              profiles.put(slug, profile);
              return "";
            });
  }

  @Test
  void foreignOriginEditIsRejected() throws Exception {
    MockHttpSession session = signIn("writer@example.test", "writer-password-1");
    String csrf = csrfFromEdit(session);

    mockMvc
        .perform(
            post("/manage/edit")
                .session(session)
                .header("Origin", "https://evil.example")
                .params(editForm(csrf, PRICE_NEW)))
        .andExpect(status().isForbidden());

    assertThat(firstPrice(profiles.get(SLUG))).isEqualTo(PRICE);
  }

  @Test
  void loggedOutReplayOfCapturedEditFails() throws Exception {
    MockHttpSession session = signIn("writer@example.test", "writer-password-1");
    String csrf = csrfFromEdit(session);
    MultiValueMap<String, String> form = editForm(csrf, PRICE_NEW);

    mockMvc.perform(post("/manage/logout").session(session).header("Origin", ORIGIN).param("csrf", csrf));

    mockMvc
        .perform(post("/manage/edit").session(session).header("Origin", ORIGIN).params(form))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/manage"));

    assertThat(firstPrice(profiles.get(SLUG))).isEqualTo(PRICE);
  }

  @Test
  void legitimateSameOriginEditSucceeds() throws Exception {
    MockHttpSession session = signIn("writer@example.test", "writer-password-1");
    String csrf = csrfFromEdit(session);

    mockMvc
        .perform(post("/manage/edit").session(session).header("Origin", ORIGIN).params(editForm(csrf, PRICE_NEW)))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/manage/edit?slug=" + SLUG + "&saved=1"));

    assertThat(firstPrice(profiles.get(SLUG))).isEqualTo(PRICE_NEW);
  }

  @Test
  void repeatedFailedLoginIsThrottled() throws Exception {
    // Dedicated client address so lockout does not poison other tests in this context.
    String client = "198.51.100.22";
    MvcResult loginPage =
        mockMvc
            .perform(get("/manage").with(request -> {
              request.setRemoteAddr(client);
              return request;
            }))
            .andExpect(status().isOk())
            .andReturn();
    String csrf = csrf(loginPage.getResponse().getContentAsString());
    MockHttpSession session = (MockHttpSession) loginPage.getRequest().getSession(true);

    for (int i = 0; i < 8; i++) {
      MvcResult attempt =
          mockMvc
              .perform(
                  post("/manage/login")
                      .session(session)
                      .with(request -> {
                        request.setRemoteAddr(client);
                        return request;
                      })
                      .header("Origin", ORIGIN)
                      .param("csrf", csrf)
                      .param("email", "writer@example.test")
                      .param("password", "wrong-password-" + i))
              .andExpect(status().is3xxRedirection())
              .andReturn();
      assertThat(attempt.getResponse().getRedirectedUrl()).isEqualTo("/manage?error=1");
      session = (MockHttpSession) attempt.getRequest().getSession(true);
      csrf =
          csrf(
              mockMvc
                  .perform(get("/manage").session(session).with(request -> {
                    request.setRemoteAddr(client);
                    return request;
                  }))
                  .andExpect(status().isOk())
                  .andReturn()
                  .getResponse()
                  .getContentAsString());
    }

    MvcResult locked =
        mockMvc
            .perform(
                post("/manage/login")
                    .session(session)
                    .with(request -> {
                      request.setRemoteAddr(client);
                      return request;
                    })
                    .header("Origin", ORIGIN)
                    .param("csrf", csrf)
                    .param("email", "writer@example.test")
                    .param("password", "wrong-password-final"))
            .andExpect(status().is3xxRedirection())
            .andReturn();
    assertThat(locked.getResponse().getRedirectedUrl()).isEqualTo("/manage?error=locked");
  }

  @Test
  void loginRotatesSessionId() throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    String csrf = csrf(loginPage.getResponse().getContentAsString());
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    String before = preLogin.getId();

    MvcResult loggedIn =
        mockMvc
            .perform(
                post("/manage/login")
                    .session(preLogin)
                    .header("Origin", ORIGIN)
                    .param("csrf", csrf)
                    .param("email", "writer@example.test")
                    .param("password", "writer-password-1"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/manage"))
            .andReturn();

    MockHttpSession after = (MockHttpSession) loggedIn.getRequest().getSession(false);
    assertThat(after).isNotNull();
    assertThat(after.getId()).isNotEqualTo(before);
    assertThat(after.getAttribute(ManageAuth.ACCOUNT)).isInstanceOf(Long.class);
  }

  @Test
  void productionCookieFlagsAreConfigured() {
    assertThat(environment.getProperty("server.servlet.session.cookie.name")).isEqualTo("manage_session");
    assertThat(environment.getProperty("server.servlet.session.cookie.http-only")).isEqualTo("true");
    assertThat(environment.getProperty("server.servlet.session.cookie.same-site")).isEqualToIgnoringCase("lax");
    assertThat(environment.getProperty("server.servlet.session.cookie.secure")).isEqualTo("true");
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
                    .header("Origin", ORIGIN)
                    .param("csrf", csrf)
                    .param("email", email)
                    .param("password", password))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/manage"))
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession();
  }

  private String csrfFromEdit(MockHttpSession session) throws Exception {
    MvcResult page =
        mockMvc
            .perform(get("/manage/edit").session(session).param("slug", SLUG))
            .andExpect(status().isOk())
            .andReturn();
    return csrf(page.getResponse().getContentAsString());
  }

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    assertThat(matcher.find()).as("csrf token in HTML").isTrue();
    return matcher.group(1);
  }

  private static MultiValueMap<String, String> editForm(String csrf, String price) {
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf);
    form.add("slug", SLUG);
    form.add("revision", "1");
    form.add("name", "Write Guard Café");
    form.add("phone", "+49 30 555555");
    form.add("street", "Sample Street 1");
    form.add("postalCode", "10115");
    form.add("city", "Berlin");
    form.add("place", "Mitte");
    form.add("description", "A short place description for write-protection coverage.");
    form.add("about", "Guests should read this about text on the public page.");
    form.add("groupTitle", "Menu");
    form.add("groupNote", "");
    form.add("itemName0", "House dish");
    form.add("itemDetail0", "Seasonal");
    form.add("itemPrice0", price);
    return form;
  }

  private static BrandProfile sampleProfile(String name, String price) {
    return new BrandProfile(
        name,
        "A short place description for write-protection coverage.",
        "Guests should read this about text on the public page.",
        "Sample Street 1",
        "10115",
        "Berlin",
        "Mitte",
        "+49 30 555555",
        java.util.List.of(),
        java.util.List.of(),
        java.util.List.of(
            new BrandProfile.MenuGroup(
                "menu",
                "Menu",
                "",
                java.util.List.of(new BrandProfile.Dish("house-dish", "House dish", "Seasonal", price)))),
        java.util.List.of(),
        java.util.List.of(),
        1L);
  }

  private static String firstPrice(BrandProfile profile) {
    return profile.groups().get(0).items().get(0).price();
  }
}
