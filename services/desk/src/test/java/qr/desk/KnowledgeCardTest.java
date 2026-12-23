package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneOffset;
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

/** QR-68: staff see approved unexpired answers only. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-knowledge;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class KnowledgeCardTest {
  private static final String ORIGIN = "http://localhost";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private ManageAuth auth;
  @Autowired private MembershipRepository memberships;
  @Autowired private KnowledgeStore knowledge;

  @Test
  void staffSeeApprovedCurrentAnswerOnly() throws Exception {
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
        values ('know-owner@example.test', ?, 'owner', 'know-cafe', 'Know Cafe', 1, 0, true)
        """,
        auth.hash("know-password"));
    long owner = jdbc.queryForObject("select id from accounts where email = 'know-owner@example.test'", Long.class);
    memberships.attachOwner(owner, "know-cafe", "Know Cafe");
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
        values ('know-staff@example.test', ?, 'member', 'know-cafe', 'Know Cafe', 1, 0, true)
        """,
        auth.hash("staff-password"));
    long staff = jdbc.queryForObject("select id from accounts where email = 'know-staff@example.test'", Long.class);
    long location = jdbc.queryForObject("select id from locations where slug = 'know-cafe'", Long.class);
    long org = jdbc.queryForObject("select organization_id from locations where slug = 'know-cafe'", Long.class);
    jdbc.update(
        "insert into memberships (account_id, organization_id, location_id, role) values (?, ?, ?, 'staff')",
        staff,
        org,
        location);

    long future = LocalDate.now(ZoneOffset.UTC).plusDays(10).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    long past = LocalDate.now(ZoneOffset.UTC).minusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    long draft = knowledge.saveDraft("know-cafe", "Draft question", "Draft answer", "Owner note", future);
    long live = knowledge.saveDraft("know-cafe", "Live question", "Live answer", "Menu sheet", future);
    knowledge.approve("know-cafe", live);
    long expired = knowledge.saveDraft("know-cafe", "Old question", "Old answer", "Old sheet", past);
    knowledge.approve("know-cafe", expired);
    knowledge.saveDraft("other-cafe", "Other question", "Other answer", "Other source", future);

    MockHttpSession staffSession = signIn("know-staff@example.test", "staff-password");
    String staffHtml =
        mockMvc
            .perform(get("/manage/knowledge").session(staffSession).param("slug", "know-cafe"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(staffHtml).contains("Live answer").doesNotContain("Draft answer").doesNotContain("Old answer").doesNotContain("Other answer");
    mockMvc
        .perform(get("/manage/knowledge").session(staffSession).param("slug", "other-cafe"))
        .andExpect(status().isForbidden());

    MockHttpSession ownerSession = signIn("know-owner@example.test", "know-password");
    String ownerHtml =
        mockMvc
            .perform(get("/manage/knowledge").session(ownerSession).param("slug", "know-cafe"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(ownerHtml).contains("Draft answer").contains("Old answer");
    assertThat(draft).isPositive();
  }

  private MockHttpSession signIn(String email, String password) throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    MockHttpSession pre = (MockHttpSession) loginPage.getRequest().getSession(true);
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf(loginPage.getResponse().getContentAsString()));
    form.add("email", email);
    form.add("password", password);
    MvcResult logged =
        mockMvc
            .perform(post("/manage/login").session(pre).header("Origin", ORIGIN).params(form))
            .andExpect(status().is3xxRedirection())
            .andReturn();
    return (MockHttpSession) logged.getRequest().getSession(false);
  }

  private static String csrf(String html) {
    java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"").matcher(html);
    if (!matcher.find()) throw new IllegalStateException("csrf");
    return matcher.group(1);
  }
}
