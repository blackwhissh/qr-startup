package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** QR-59: cross-account export fails, last owner and legal hold block close, repeat close is safe. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-close;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class AccountCloseTest {
  private static final String ORIGIN = "http://localhost";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private ManageAuth auth;
  @Autowired private MembershipRepository memberships;
  @Autowired private AccountCloseService closures;

  @Test
  void exportTransferAndCloseStayInsideTheAccount() throws Exception {
    seed("alpha", "alpha-owner@example.test", "alpha-two@example.test");
    seed("beta", "beta-owner@example.test", null);

    MockHttpSession alpha = signIn("alpha-owner@example.test");
    mockMvc.perform(get("/api/account/export").session(alpha).param("slug", "beta")).andExpect(status().isForbidden());
    mockMvc.perform(get("/api/account/export").session(alpha).param("slug", "alpha")).andExpect(status().isOk());

    Account betaOwner = authAccount("beta-owner@example.test");
    assertThatThrownBy(() -> closures.close(betaOwner, "beta"))
        .isInstanceOf(BusinessService.ManageException.class)
        .hasMessageContaining("last owner");

    Account owner = authAccount("alpha-owner@example.test");
    closures.transfer(owner, "alpha", "alpha-two@example.test");
    assertThat(memberships.role(owner.id(), "alpha")).contains("admin");
    long third = insert("alpha-three@example.test", "alpha");
    memberships.add(third, "alpha", "owner");

    Account operator = authAccount("operator@localhost");
    closures.hold(operator, "alpha", "dispute");
    Account second = authAccount("alpha-two@example.test");
    assertThatThrownBy(() -> closures.close(second, "alpha"))
        .isInstanceOf(BusinessService.ManageException.class)
        .hasMessageContaining("legal hold");

    jdbc.update("delete from organization_holds where slug = 'alpha'");
    var first = closures.close(second, "alpha");
    var again = closures.close(authAccount("alpha-three@example.test"), "alpha");
    assertThat(again.get("status")).isEqualTo(first.get("status"));
    assertThat(jdbc.queryForObject("select count(*) from account_closures where slug = 'alpha'", Integer.class)).isEqualTo(1);
  }

  private void seed(String slug, String ownerEmail, String secondEmail) {
    memberships.attachOwner(insert(ownerEmail, slug), slug, slug);
    jdbc.update("update accounts set email_verified = true where email = ?", ownerEmail);
    if (secondEmail != null) {
      long id = insert(secondEmail, slug);
      memberships.add(id, slug, "owner");
      jdbc.update("update accounts set email_verified = true where email = ?", secondEmail);
    }
  }

  private long insert(String email, String slug) {
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
        values (?, ?, 'owner', ?, ?, 1, 0, true)
        """,
        email,
        auth.hash("close-password"),
        slug,
        slug);
    return jdbc.queryForObject("select id from accounts where email = ?", Long.class, email);
  }

  private Account authAccount(String email) {
    return jdbc.query(
            "select id, email, password_hash, role, company_slug, company_name, session_version from accounts where email = ?",
            (rs, row) ->
                new Account(
                    rs.getLong("id"),
                    rs.getString("email"),
                    rs.getString("password_hash"),
                    rs.getString("role"),
                    null,
                    rs.getString("company_slug"),
                    rs.getString("company_name"),
                    rs.getInt("session_version")),
            email)
        .getFirst();
  }

  private MockHttpSession signIn(String email) throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf(loginPage.getResponse().getContentAsString()));
    form.add("email", email);
    form.add("password", "close-password");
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
