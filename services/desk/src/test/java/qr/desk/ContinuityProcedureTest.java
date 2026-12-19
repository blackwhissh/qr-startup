package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/** QR-71: a simulated outage shows the approved procedure and records acknowledgement. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-continuity;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class ContinuityProcedureTest {
  private static final String ORIGIN = "http://localhost";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private ManageAuth auth;
  @Autowired private MembershipRepository memberships;
  @Autowired private ContinuityStore continuity;

  @Test
  void outageShowsApprovedVersionAndRecordsAcknowledgement() throws Exception {
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
        values ('cont-owner@example.test', ?, 'owner', 'cont-cafe', 'Cont Cafe', 1, 0, true)
        """,
        auth.hash("cont-password"));
    long owner = jdbc.queryForObject("select id from accounts where email = 'cont-owner@example.test'", Long.class);
    memberships.attachOwner(owner, "cont-cafe", "Cont Cafe");
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
        values ('cont-staff@example.test', ?, 'member', 'cont-cafe', 'Cont Cafe', 1, 0, true)
        """,
        auth.hash("staff-password"));
    long staff = jdbc.queryForObject("select id from accounts where email = 'cont-staff@example.test'", Long.class);
    long location = jdbc.queryForObject("select id from locations where slug = 'cont-cafe'", Long.class);
    long org = jdbc.queryForObject("select organization_id from locations where slug = 'cont-cafe'", Long.class);
    jdbc.update(
        "insert into memberships (account_id, organization_id, location_id, role) values (?, ?, ?, 'staff')",
        staff,
        org,
        location);

    continuity.saveDraft("cont-cafe", "Power cut", "Draft steps stay private", "Owner phone", "staff");
    continuity.saveDraft("cont-cafe", "Power cut approved", "Use the torch and call the owner", "Owner phone", "staff");
    long approved =
        jdbc.queryForObject(
            "select id from continuity_procedures where title = 'Power cut approved'", Long.class);
    continuity.approve("cont-cafe", approved);
    continuity.saveDraft("cont-cafe", "Owner only", "Owner cash plan", "Bank phone", "owner");
    long ownerOnly = jdbc.queryForObject("select id from continuity_procedures where title = 'Owner only'", Long.class);
    continuity.approve("cont-cafe", ownerOnly);

    MockHttpSession staffSession = signIn("cont-staff@example.test", "staff-password");
    String outage =
        mockMvc
            .perform(get("/manage/continuity").session(staffSession).param("slug", "cont-cafe").param("outage", "1"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(outage)
        .contains("Use the torch and call the owner")
        .contains("Owner phone")
        .contains("version 2")
        .doesNotContain("Draft steps stay private")
        .doesNotContain("Owner cash plan")
        .doesNotContain("Save draft");

    String csrf = csrf(outage);
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf);
    form.add("slug", "cont-cafe");
    form.add("id", Long.toString(approved));
    form.add("outage", "1");
    mockMvc
        .perform(post("/manage/continuity/ack").session(staffSession).header("Origin", ORIGIN).params(form))
        .andExpect(status().is3xxRedirection());
    assertThat(continuity.acknowledged(approved, staff)).isTrue();
    mockMvc
        .perform(post("/manage/continuity/ack").session(staffSession).header("Origin", ORIGIN).params(form))
        .andExpect(status().is3xxRedirection());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from continuity_acks where procedure_id = ? and account_id = ?",
                Integer.class,
                approved,
                staff))
        .isEqualTo(1);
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
