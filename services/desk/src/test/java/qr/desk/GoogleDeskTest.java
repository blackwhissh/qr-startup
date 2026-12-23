package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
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

/** QR-63: the Google page saves a connection and never echoes the token. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-google;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class GoogleDeskTest {
  private static final String ORIGIN = "http://localhost";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private ManageAuth auth;
  @Autowired private MembershipRepository memberships;
  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  @Test
  void ownerSavesConnectionWithoutSeeingTheToken() throws Exception {
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
        values ('google-owner@example.test', ?, 'owner', 'google-desk', 'Google Desk', 1, 0, true)
        """,
        auth.hash("google-password"));
    long id = jdbc.queryForObject("select id from accounts where email = 'google-owner@example.test'", Long.class);
    memberships.attachOwner(id, "google-desk", "Google Desk");
    when(catalog.findBySlug(anyString()))
        .thenReturn(Optional.of(new Company(1, "google-desk", "Google Desk", "cafe", "Europe/Berlin", "de")));
    when(analytics.googleStatus("google-desk")).thenReturn(Map.of("connected", false, "revoked", false));
    when(analytics.googleConnect(anyString(), anyString(), anyString(), anyString(), anyString(), anyLong()))
        .thenReturn(Map.of("connected", true));

    MockHttpSession session = signIn();
    String page =
        mockMvc
            .perform(get("/manage/google").session(session).param("slug", "google-desk"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(page).contains("Connect this location").doesNotContain("refresh-secret-value");

    MvcResult form = mockMvc.perform(get("/manage/google").session(session).param("slug", "google-desk")).andReturn();
    MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
    body.add("csrf", csrf(form.getResponse().getContentAsString()));
    body.add("slug", "google-desk");
    body.add("accountId", "acct");
    body.add("locationId", "loc");
    body.add("refreshToken", "refresh-secret-value");
    body.add("accessToken", "access-secret-value");
    mockMvc
        .perform(post("/manage/google/connect").session(session).header("Origin", ORIGIN).params(body))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/manage/google?slug=google-desk"));

    when(analytics.googleStatus("google-desk")).thenReturn(Map.of("connected", true, "revoked", false));
    String saved =
        mockMvc
            .perform(get("/manage/google").session(session).param("slug", "google-desk"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(saved).contains("Connected").doesNotContain("refresh-secret-value").doesNotContain("access-secret-value");
  }

  private MockHttpSession signIn() throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf(loginPage.getResponse().getContentAsString()));
    form.add("email", "google-owner@example.test");
    form.add("password", "google-password");
    MvcResult loggedIn =
        mockMvc
            .perform(post("/manage/login").session(preLogin).header("Origin", ORIGIN).params(form))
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
