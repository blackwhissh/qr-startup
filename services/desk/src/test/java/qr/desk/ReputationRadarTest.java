package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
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

/** QR-65: one review creates one alert, and a draft stays off the public page text. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-reputation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class ReputationRadarTest {
  private static final String ORIGIN = "http://localhost";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private ManageAuth auth;
  @Autowired private MembershipRepository memberships;
  @Autowired private ReputationStore reputation;
  @MockitoBean private AnalyticsClient analytics;

  @Test
  void oneReviewCreatesOneAlertAndDraftStaysPrivate() throws Exception {
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
        values ('radar-owner@example.test', ?, 'owner', 'radar-cafe', 'Radar Cafe', 1, 0, true)
        """,
        auth.hash("radar-password"));
    long id = jdbc.queryForObject("select id from accounts where email = 'radar-owner@example.test'", Long.class);
    memberships.attachOwner(id, "radar-cafe", "Radar Cafe");
    when(analytics.reviews("radar-cafe"))
        .thenReturn(
            Map.of(
                "items",
                List.of(Map.of("reviewId", "rev-9", "reviewerName", "Ada", "stars", 2))));

    MockHttpSession session = signIn();
    String first =
        mockMvc
            .perform(get("/manage/reputation").session(session).param("slug", "radar-cafe"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String second =
        mockMvc
            .perform(get("/manage/reputation").session(session).param("slug", "radar-cafe"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(first).contains("New review rev-9").contains("Limited sample");
    assertThat(second).contains("New review rev-9");
    assertThat(reputation.alertCount("radar-cafe")).isEqualTo(1);

    MvcResult page = mockMvc.perform(get("/manage/reputation").session(session).param("slug", "radar-cafe")).andReturn();
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf(page.getResponse().getContentAsString()));
    form.add("slug", "radar-cafe");
    form.add("reviewId", "rev-9");
    form.add("body", "Private thanks");
    mockMvc
        .perform(post("/manage/reputation/draft").session(session).header("Origin", ORIGIN).params(form))
        .andExpect(status().is3xxRedirection());
    assertThat(reputation.draft("radar-cafe", "rev-9")).isEqualTo("Private thanks");
    String saved =
        mockMvc
            .perform(get("/manage/reputation").session(session).param("slug", "radar-cafe"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(saved).contains("Private thanks").contains("same public review option");
  }

  private MockHttpSession signIn() throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf(loginPage.getResponse().getContentAsString()));
    form.add("email", "radar-owner@example.test");
    form.add("password", "radar-password");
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
