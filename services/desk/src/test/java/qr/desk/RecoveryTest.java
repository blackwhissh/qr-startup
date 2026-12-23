package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/** QR-34: reset hides membership, tokens are single-use, and reset ends the old session. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-recovery;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class RecoveryTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final Pattern TOKEN = Pattern.compile("token=([0-9a-f]{48})");
  private static final String SLUG = "alpha-bistro";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TestMailAdapter mail;
  @Autowired private RecoveryService recovery;

  @BeforeEach
  void seed() {
    if (accounts.findOwner(SLUG).isEmpty()) {
      accounts.insertOwner("alpha@example.test", auth.hash("alpha-password-1"), SLUG, "Alpha Bistro");
    }
  }

  @Test
  void recoverResponseHidesMembership() throws Exception {
    String known = recover("alpha@example.test");
    String unknown = recover("nobody@example.test");
    assertThat(known).contains(RecoveryService.GENERIC);
    assertThat(unknown).contains(RecoveryService.GENERIC);
    assertThat(mail.lastTo("alpha@example.test")).isNotNull();
    assertThat(mail.lastTo("nobody@example.test")).isNull();
  }

  @Test
  void resetEndsSessionAndRejectsReuseAndExpiry() throws Exception {
    MockHttpSession session = signIn("alpha@example.test", "alpha-password-1");
    recover("alpha@example.test");
    String token = token(mail.lastTo("alpha@example.test").body());

    MvcResult form = mockMvc.perform(get("/manage/reset").param("token", token)).andExpect(status().isOk()).andReturn();
    MockHttpSession resetSession = (MockHttpSession) form.getRequest().getSession(true);
    mockMvc
        .perform(
            post("/manage/reset")
                .session(resetSession)
                .param("csrf", csrf(form.getResponse().getContentAsString()))
                .param("token", token)
                .param("password", "alpha-password-9"))
        .andExpect(status().isOk());

    mockMvc
        .perform(get("/api/analytics/dashboard").session(session).param("company", SLUG))
        .andExpect(status().isUnauthorized());
    mockMvc
        .perform(get("/manage/reset").param("token", token))
        .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("not valid"));

    recover("alpha@example.test");
    String expired = token(mail.lastTo("alpha@example.test").body());
    jdbc.update("update account_tokens set expires_at = 1 where used_at is null");
    mockMvc
        .perform(get("/manage/reset").param("token", expired))
        .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("not valid"));

    signIn("alpha@example.test", "alpha-password-9");
  }

  @Test
  void verifyTokenIsSingleUse() throws Exception {
    long id = accounts.findOwner(SLUG).orElseThrow().id();
    jdbc.update("update accounts set email_verified = false where id = ?", id);
    recovery.requestVerify("alpha@example.test");
    String token = token(mail.lastTo("alpha@example.test").body());
    mockMvc
        .perform(get("/manage/verify").param("token", token))
        .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("Email verified"));
    mockMvc
        .perform(get("/manage/verify").param("token", token))
        .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains("not valid"));
    signIn("alpha@example.test", "alpha-password-1");
  }

  private String recover(String email) throws Exception {
    MvcResult form = mockMvc.perform(get("/manage/recover")).andExpect(status().isOk()).andReturn();
    MockHttpSession session = (MockHttpSession) form.getRequest().getSession(true);
    MvcResult posted =
        mockMvc
            .perform(
                post("/manage/recover")
                    .session(session)
                    .param("csrf", csrf(form.getResponse().getContentAsString()))
                    .param("email", email))
            .andExpect(status().isOk())
            .andReturn();
    return posted.getResponse().getContentAsString();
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

  private static String token(String body) {
    Matcher matcher = TOKEN.matcher(body);
    assertThat(matcher.find()).isTrue();
    return matcher.group(1);
  }

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    assertThat(matcher.find()).as("csrf").isTrue();
    return matcher.group(1);
  }
}
