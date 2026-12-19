package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** QR-61: a two-site owner can compare, a one-site manager cannot read another site. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-compare;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class LocationCompareTest {
  private static final String ORIGIN = "http://localhost";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private ManageAuth auth;
  @Autowired private MembershipRepository memberships;
  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  @Test
  void ownerComparesTwoSitesAndManagerCannotFetchAnother() throws Exception {
    memberships.attachOwner(insert("pair-owner@example.test", "north-cafe"), "north-cafe", "North");
    memberships.attachOwner(
        jdbc.queryForObject("select id from accounts where email = 'pair-owner@example.test'", Long.class),
        "south-cafe",
        "South");
    long manager = insert("north-manager@example.test", "north-cafe");
    memberships.add(manager, "north-cafe", "manager");
    jdbc.update("update accounts set email_verified = true");
    when(catalog.findBySlug(anyString()))
        .thenAnswer(
            call -> {
              String slug = call.getArgument(0);
              if ("south-cafe".equals(slug)) return Optional.empty();
              return Optional.of(new Company(1, slug, slug, "cafe", "Europe/Berlin", "de"));
            });
    jdbc.update(
        """
        insert into invoices (id, organization_id, currency, subtotal, tax, total, tax_name, status, issued_at)
        select 'inv_eur', organization_id, 'EUR', 1000, 190, 1190, 'VAT', 'paid', 1 from locations where slug = 'north-cafe'
        """);
    jdbc.update(
        """
        insert into invoices (id, organization_id, currency, subtotal, tax, total, tax_name, status, issued_at)
        select 'inv_gel', organization_id, 'GEL', 2000, 0, 2000, 'VAT', 'paid', 2 from locations where slug = 'south-cafe'
        """);
    when(analytics.placementCompare(anyString(), anyInt(), anyString(), anyString(), anyString(), anyString()))
        .thenAnswer(
            call -> {
              String slug = call.getArgument(0);
              return Map.of("opens", "north-cafe".equals(slug) ? 4 : 7, "actions", 1);
            });

    MockHttpSession owner = signIn("pair-owner@example.test", "compare-password");
    String body =
        mockMvc
            .perform(get("/api/locations/compare").session(owner))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(body).contains("north-cafe").contains("south-cafe").contains("\"opens\":4").contains("\"opens\":7");
    assertThat(body).contains("\"name\":\"South\"");
    String home =
        mockMvc
            .perform(get("/manage").session(owner).param("slug", "south-cafe"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(home).contains("south-cafe").contains("/manage/edit?slug=south-cafe");
    assertThat(body).contains("\"EUR\":1190").contains("\"GEL\":2000").doesNotContain("\"EUR\":3190");

    MockHttpSession managerSession = signIn("north-manager@example.test", "compare-password");
    mockMvc
        .perform(get("/api/locations/compare").session(managerSession).param("slug", "south-cafe"))
        .andExpect(status().isForbidden());
    String own =
        mockMvc
            .perform(get("/api/locations/compare").session(managerSession))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(own).contains("north-cafe").doesNotContain("south-cafe");
  }

  private long insert(String email, String slug) {
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
        values (?, ?, 'owner', ?, ?, 1, 0, true)
        """,
        email,
        auth.hash("compare-password"),
        slug,
        slug);
    return jdbc.queryForObject("select id from accounts where email = ?", Long.class, email);
  }

  private MockHttpSession signIn(String email, String password) throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf(loginPage.getResponse().getContentAsString()));
    form.add("email", email);
    form.add("password", password);
    MvcResult loggedIn =
        mockMvc
            .perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/manage/login")
                    .session(preLogin)
                    .header("Origin", ORIGIN)
                    .params(form))
            .andExpect(status().is3xxRedirection())
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession(false);
  }

  private static String csrf(String html) {
    java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"").matcher(html);
    if (!matcher.find()) throw new IllegalStateException("csrf");
    return matcher.group(1);
  }
}
