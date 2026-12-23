package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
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
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Owner form posts often omit a charset. The desk filter reads the slug before the
 * controller, so the body must already be decoded as UTF-8 or a euro price is rejected.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-owner-euro;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class OwnerEuroPriceTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String SLUG = "euro-cafe";

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  private final Map<String, BrandProfile> profiles = new ConcurrentHashMap<>();
  private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

  @BeforeEach
  void seed() {
    profiles.clear();
    profiles.put(SLUG, sample("2,60 €"));
    if (accounts.findOwner(SLUG).isEmpty()) {
      accounts.insertOwner("euro@example.test", auth.hash("euro-password-1"), SLUG, "Euro Café");
    }
    when(catalog.findBySlug(anyString()))
        .thenAnswer(
            invocation ->
                SLUG.equals(invocation.getArgument(0, String.class))
                    ? Optional.of(new Company(1, SLUG, "Euro Café", "cafe", "Europe/Berlin", "de"))
                    : Optional.empty());
    when(catalog.profile(anyString())).thenAnswer(invocation -> profiles.get(invocation.getArgument(0, String.class)));
    when(catalog.hasDraft(anyString())).thenReturn(false);
    when(catalog.saveDraft(anyString(), any(BrandProfile.class), anyString()))
        .thenAnswer(
            invocation -> {
              profiles.put(invocation.getArgument(0, String.class), invocation.getArgument(1, BrandProfile.class));
              return "";
            });
  }

  @Test
  void ownerCanSaveAEuroPriceWhenTheBrowserOmitsCharset() throws Exception {
    HttpResponse<String> loginPage = get("/manage", null);
    String cookie = cookie(loginPage);
    String loginBody =
        "csrf="
            + csrf(loginPage.body())
            + "&email="
            + URLEncoder.encode("euro@example.test", StandardCharsets.UTF_8)
            + "&password="
            + URLEncoder.encode("euro-password-1", StandardCharsets.UTF_8);
    HttpResponse<String> loggedIn = post("/manage/login", loginBody, cookie);
    assertThat(loggedIn.statusCode()).isBetween(300, 399);
    cookie = cookie(loggedIn).isBlank() ? cookie : cookie(loggedIn);

    HttpResponse<String> prices = get("/manage/prices?slug=" + SLUG, cookie);
    assertThat(prices.statusCode()).isEqualTo(200);
    String body =
        "csrf="
            + csrf(prices.body())
            + "&slug="
            + SLUG
            + "&revision=1&itemPrice0="
            + URLEncoder.encode("3,40 €", StandardCharsets.UTF_8);
    HttpResponse<String> saved = post("/manage/prices/draft", body, cookie);
    assertThat(saved.statusCode()).isEqualTo(303);
    assertThat(saved.headers().firstValue("Location")).hasValue("/manage/prices?slug=" + SLUG + "&saved=draft");
    assertThat(profiles.get(SLUG).groups().get(0).items().get(0).price()).isEqualTo("3,40 €");
  }

  private HttpResponse<String> get(String path, String cookie) throws Exception {
    HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET();
    if (cookie != null) builder.header("Cookie", cookie);
    return http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
  }

  private HttpResponse<String> post(String path, String body, String cookie) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("Cookie", cookie)
            .header("Origin", "http://127.0.0.1:" + port)
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
            .build();
    return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
  }

  private static String cookie(HttpResponse<String> response) {
    return response.headers().allValues("Set-Cookie").stream()
        .filter(value -> value.startsWith("manage_session="))
        .map(value -> value.split(";", 2)[0])
        .findFirst()
        .orElse("");
  }

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    assertThat(matcher.find()).isTrue();
    return matcher.group(1);
  }

  private static BrandProfile sample(String price) {
    return new BrandProfile(
        "Euro Café",
        "A short place description for euro price coverage.",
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
