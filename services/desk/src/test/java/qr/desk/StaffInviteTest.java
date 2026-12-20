package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** QR-33: invitations expire and cannot be reused; removal ends the session; last owner stays. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-invites;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class StaffInviteTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final Pattern TOKEN = Pattern.compile("token=([0-9a-f]{48})");
  private static final String SLUG = "alpha-bistro";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;
  @Autowired private JdbcTemplate jdbc;

  @BeforeEach
  void seed() {
    if (accounts.findOwner(SLUG).isEmpty()) {
      accounts.insertOwner("alpha@example.test", auth.hash("alpha-password-1"), SLUG, "Alpha Bistro");
    }
  }

  @Test
  void inviteIsSingleUseAndExpires() throws Exception {
    MockHttpSession owner = signIn("alpha@example.test", "alpha-password-1");
    String token = createInvite(owner, "staff@example.test");

    accept(token, "staff-password-1").andExpect(status().is3xxRedirection());
    mockMvc
        .perform(get("/manage/invite").param("token", token))
        .andExpect(status().isOk())
        .andExpect(
            result -> {
              String html = result.getResponse().getContentAsString();
              assertThat(html).contains("not valid");
              assertThat(html).doesNotContain("Accept invitation");
            });

    String expired = createInvite(owner, "late@example.test");
    jdbc.update("update invitations set expires_at = 1 where email = 'late@example.test'");
    mockMvc
        .perform(get("/manage/invite").param("token", expired))
        .andExpect(status().isOk())
        .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("not valid"));
  }

  @Test
  void removalEndsAccessAndLastOwnerStays() throws Exception {
    MockHttpSession owner = signIn("alpha@example.test", "alpha-password-1");
    String token = createInvite(owner, "crew@example.test");
    accept(token, "crew-password-1").andExpect(redirectedUrl("/manage"));
    MockHttpSession staff = signIn("crew@example.test", "crew-password-1");
    mockMvc.perform(get("/manage/team").session(staff).param("slug", SLUG)).andExpect(status().isForbidden());

    long staffId = accounts.findByEmail("crew@example.test").orElseThrow().id();
    mockMvc
        .perform(
            post("/manage/team/remove")
                .session(owner)
                .param("csrf", csrf(owner))
                .param("slug", SLUG)
                .param("accountId", Long.toString(staffId)))
        .andExpect(status().is3xxRedirection());
    mockMvc.perform(get("/manage").session(staff)).andExpect(status().isOk());
    mockMvc
        .perform(get("/api/analytics/dashboard").session(staff).param("company", SLUG))
        .andExpect(status().isUnauthorized());

    long ownerId = accounts.findOwner(SLUG).orElseThrow().id();
    MvcResult rejected =
        mockMvc
            .perform(
                post("/manage/team/remove")
                    .session(owner)
                    .param("csrf", csrf(owner))
                    .param("slug", SLUG)
                    .param("accountId", Long.toString(ownerId)))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(rejected.getResponse().getContentAsString()).contains("last owner");
    assertThat(accounts.findOwner(SLUG)).isPresent();
  }

  private String createInvite(MockHttpSession owner, String email) throws Exception {
    MvcResult created =
        mockMvc
            .perform(
                post("/manage/team/invite")
                    .session(owner)
                    .param("csrf", csrf(owner))
                    .param("slug", SLUG)
                    .param("email", email)
                    .param("role", "staff"))
            .andExpect(status().isOk())
            .andReturn();
    Matcher matcher = TOKEN.matcher(created.getResponse().getContentAsString());
    assertThat(matcher.find()).isTrue();
    return matcher.group(1);
  }

  private org.springframework.test.web.servlet.ResultActions accept(String token, String password) throws Exception {
    MvcResult form = mockMvc.perform(get("/manage/invite").param("token", token)).andExpect(status().isOk()).andReturn();
    MockHttpSession session = (MockHttpSession) form.getRequest().getSession(true);
    return mockMvc.perform(
        post("/manage/invite")
            .session(session)
            .param("csrf", csrf(form.getResponse().getContentAsString()))
            .param("token", token)
            .param("password", password));
  }

  private MockHttpSession signIn(String email, String password) throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    MvcResult loggedIn =
        mockMvc
            .perform(
                post("/manage/login")
                    .session(preLogin)
                    .param("csrf", csrf(loginPage.getResponse().getContentAsString()))
                    .param("email", email)
                    .param("password", password))
            .andExpect(status().is3xxRedirection())
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession();
  }

  private String csrf(MockHttpSession session) throws Exception {
    MvcResult page = mockMvc.perform(get("/manage/team").session(session).param("slug", SLUG)).andReturn();
    return csrf(page.getResponse().getContentAsString());
  }

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    assertThat(matcher.find()).as("csrf token in HTML").isTrue();
    return matcher.group(1);
  }
}
