package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/**
 * QR-12: two distinct owners on PostgreSQL-mode storage — own price persists; invalid and
 * cross-owner saves leave both profiles unchanged; reserved cafe cannot be recreated.
 */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-two-owner;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class TwoOwnerEditGuardTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String OWNER_A = "alpha-bistro";
  private static final String OWNER_B = "beta-bakery";
  private static final String PRICE_A = "8,50 €";
  private static final String PRICE_B = "3,20 €";
  private static final String PRICE_A_NEW = "9,00 €";
  private static final String PRICE_TOO_LONG = "1234567890123456789012345"; // 25 chars

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  private final Map<String, Company> companies = new ConcurrentHashMap<>();
  private final Map<String, BrandProfile> profiles = new ConcurrentHashMap<>();

  @BeforeEach
  void seedTwoBusinesses() {
    companies.clear();
    profiles.clear();
    companies.put(OWNER_A, new Company(1, OWNER_A, "Alpha Bistro", "restaurant", "Europe/Berlin", "de"));
    companies.put(OWNER_B, new Company(2, OWNER_B, "Beta Bakery", "cafe", "Europe/Berlin", "de"));
    companies.put("cafe", new Company(3, "cafe", "Linden Café", "cafe", "Europe/Berlin", "de"));
    profiles.put(OWNER_A, sampleProfile("Alpha Bistro", PRICE_A));
    profiles.put(OWNER_B, sampleProfile("Beta Bakery", PRICE_B));
    profiles.put("cafe", sampleProfile("Linden Café", "2,60 €"));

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
  void ownPricePersistsForSignedInOwner() throws Exception {
    MockHttpSession session = signIn("alpha@example.test", "alpha-password-1");
    String csrf = csrfFromEdit(session, OWNER_A);

    mockMvc
        .perform(post("/manage/edit").session(session).params(editForm(csrf, OWNER_A, PRICE_A_NEW)))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/manage/edit?slug=" + OWNER_A + "&saved=1"));

    assertThat(firstPrice(profiles.get(OWNER_A))).isEqualTo(PRICE_A_NEW);
    assertThat(firstPrice(profiles.get(OWNER_B))).isEqualTo(PRICE_B);
    verify(catalog).saveProfile(eq(OWNER_A), any(BrandProfile.class), anyString());
    verify(catalog, never()).saveProfile(eq(OWNER_B), any(BrandProfile.class), anyString());
  }

  @Test
  void invalidPriceLeavesBothProfilesUnchanged() throws Exception {
    MockHttpSession session = signIn("alpha@example.test", "alpha-password-1");
    String csrf = csrfFromEdit(session, OWNER_A);
    BrandProfile beforeA = profiles.get(OWNER_A);
    BrandProfile beforeB = profiles.get(OWNER_B);

    MvcResult result =
        mockMvc
            .perform(post("/manage/edit").session(session).params(editForm(csrf, OWNER_A, PRICE_TOO_LONG)))
            .andExpect(status().isOk())
            .andReturn();

    assertThat(result.getResponse().getContentAsString()).contains("Enter a price such as");
    assertThat(profiles.get(OWNER_A)).isSameAs(beforeA);
    assertThat(profiles.get(OWNER_B)).isSameAs(beforeB);
    assertThat(firstPrice(profiles.get(OWNER_A))).isEqualTo(PRICE_A);
    assertThat(firstPrice(profiles.get(OWNER_B))).isEqualTo(PRICE_B);
    verify(catalog, never()).saveProfile(anyString(), any(BrandProfile.class), anyString());
  }

  @Test
  void crossOwnerSaveIsForbiddenAndLeavesBothUnchanged() throws Exception {
    MockHttpSession session = signIn("alpha@example.test", "alpha-password-1");
    String csrf = csrfFromEdit(session, OWNER_A);
    BrandProfile beforeA = profiles.get(OWNER_A);
    BrandProfile beforeB = profiles.get(OWNER_B);

    mockMvc
        .perform(post("/manage/edit").session(session).params(editForm(csrf, OWNER_B, "99,00 €")))
        .andExpect(status().isForbidden());

    assertThat(profiles.get(OWNER_A)).isSameAs(beforeA);
    assertThat(profiles.get(OWNER_B)).isSameAs(beforeB);
    assertThat(firstPrice(profiles.get(OWNER_A))).isEqualTo(PRICE_A);
    assertThat(firstPrice(profiles.get(OWNER_B))).isEqualTo(PRICE_B);
    verify(catalog, never()).saveProfile(anyString(), any(BrandProfile.class), anyString());
  }

  @Test
  void foreignWriteToReservedCafeIsForbidden() throws Exception {
    MockHttpSession session = signIn("beta@example.test", "beta-password-1");
    String csrf = csrfFromEdit(session, OWNER_B);
    BrandProfile beforeCafe = profiles.get("cafe");
    BrandProfile beforeB = profiles.get(OWNER_B);

    mockMvc
        .perform(post("/manage/edit").session(session).params(editForm(csrf, "cafe", "1,00 €")))
        .andExpect(status().isForbidden());

    assertThat(profiles.get("cafe")).isSameAs(beforeCafe);
    assertThat(profiles.get(OWNER_B)).isSameAs(beforeB);
    assertThat(firstPrice(profiles.get("cafe"))).isEqualTo("2,60 €");
    verify(catalog, never()).saveProfile(anyString(), any(BrandProfile.class), anyString());
  }

  @Test
  void reservedCafeCannotBeRecreatedFromManage() throws Exception {
    MockHttpSession session = signIn("operator@localhost", "test-manage-password");
    String csrf = csrfFromManage(session);

    MvcResult result =
        mockMvc
            .perform(
                post("/manage/businesses")
                    .session(session)
                    .param("csrf", csrf)
                    .param("name", "Café")
                    .param("kind", "cafe")
                    .param("city", "Berlin")
                    .param("street", "Unter den Linden 1")
                    .param("phone", "+49 30 123456")
                    .param("description", "A short description for the reserved slug check.")
                    .param("email", "new-cafe-owner@example.test"))
            .andExpect(status().isOk())
            .andReturn();

    assertThat(result.getResponse().getContentAsString())
        .contains("The cafe slug is reserved for the Linden demo");
    assertThat(accounts.findByEmail("new-cafe-owner@example.test")).isEmpty();
    verify(catalog, never()).create(any());
  }

  private MockHttpSession signIn(String email, String password) throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    String csrf = csrf(loginPage.getResponse().getContentAsString());
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    // ManageAuth.login invalidates the prior session and issues a new one — use that.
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

  private String csrfFromEdit(MockHttpSession session, String slug) throws Exception {
    MvcResult page =
        mockMvc.perform(get("/manage/edit").session(session).param("slug", slug)).andExpect(status().isOk()).andReturn();
    return csrf(page.getResponse().getContentAsString());
  }

  private String csrfFromManage(MockHttpSession session) throws Exception {
    MvcResult page = mockMvc.perform(get("/manage").session(session)).andExpect(status().isOk()).andReturn();
    return csrf(page.getResponse().getContentAsString());
  }

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    assertThat(matcher.find()).as("csrf token in HTML").isTrue();
    return matcher.group(1);
  }

  private static MultiValueMap<String, String> editForm(String csrf, String slug, String price) {
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf);
    form.add("slug", slug);
    form.add("revision", "1");
    form.add("name", slug.equals(OWNER_B) ? "Beta Bakery" : slug.equals("cafe") ? "Linden Café" : "Alpha Bistro");
    form.add("phone", "+49 30 555555");
    form.add("street", "Sample Street 1");
    form.add("postalCode", "10115");
    form.add("city", "Berlin");
    form.add("place", "Mitte");
    form.add("description", "A short place description for regression coverage.");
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
                "menu", "Menu", "", List.of(new BrandProfile.Dish("house-dish", "House dish", "Seasonal", price)))),
        List.of(),
        List.of(),
        1L);
  }

  private static String firstPrice(BrandProfile profile) {
    return profile.groups().get(0).items().get(0).price();
  }
}
