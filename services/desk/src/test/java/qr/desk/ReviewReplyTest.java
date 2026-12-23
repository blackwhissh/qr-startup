package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** QR-85: edit cancels approval, a duplicate send writes once, and staff cannot post. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-reply;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class ReviewReplyTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String ORIGIN = "http://localhost";
  private static final String SLUG = "reply-cafe";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private MembershipRepository memberships;
  @Autowired private ManageAuth auth;
  @Autowired private ReputationStore reputation;
  @Autowired private MockReviewReplyWriter writer;

  @Test
  void editCancelsApprovalDuplicateSendWritesOnceAndStaffCannotPost() throws Exception {
    if (accounts.findOwner(SLUG).isEmpty()) {
      accounts.insertOwner("reply-owner@example.test", auth.hash("reply-password"), SLUG, "Reply Cafe");
    }
    reputation.saveDraft(SLUG, "rev-1", "Thank you for visiting.");
    assertThat(reputation.approve(SLUG, "rev-1")).isTrue();
    reputation.saveDraft(SLUG, "rev-1", "Thank you for the kind note.");
    assertThat(reputation.approvedBody(SLUG, "rev-1")).isEmpty();

    reputation.saveDraft(SLUG, "rev-1", "Thank you for the kind note.");
    assertThat(reputation.approve(SLUG, "rev-1")).isTrue();
    MockHttpSession owner = signIn("reply-owner@example.test", "reply-password");
    String csrf = csrf(owner);
    mockMvc
        .perform(
            post("/manage/reputation/send")
                .session(owner)
                .header("Origin", ORIGIN)
                .param("csrf", csrf)
                .param("slug", SLUG)
                .param("reviewId", "rev-1"))
        .andExpect(status().is3xxRedirection());
    mockMvc
        .perform(
            post("/manage/reputation/send")
                .session(owner)
                .header("Origin", ORIGIN)
                .param("csrf", csrf)
                .param("slug", SLUG)
                .param("reviewId", "rev-1"))
        .andExpect(status().is3xxRedirection());
    assertThat(writer.sent()).hasSize(1);
    assertThat(writer.sent().getFirst().body()).isEqualTo("Thank you for the kind note.");

    if (accounts.findByEmail("reply-staff@example.test").isEmpty()) {
      accounts.insertMember("reply-staff@example.test", auth.hash("staff-password"), SLUG, "Reply Cafe");
      long staffId = accounts.findByEmail("reply-staff@example.test").orElseThrow().id();
      memberships.add(staffId, SLUG, "staff");
    }
    MockHttpSession staff = signIn("reply-staff@example.test", "staff-password");
    mockMvc
        .perform(
            post("/manage/reputation/send")
                .session(staff)
                .header("Origin", ORIGIN)
                .param("csrf", csrf(staff))
                .param("slug", SLUG)
                .param("reviewId", "rev-1"))
        .andExpect(status().isForbidden());
    assertThat(writer.sent()).hasSize(1);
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

  private String csrf(MockHttpSession session) throws Exception {
    MvcResult page = mockMvc.perform(get("/manage").session(session)).andExpect(status().isOk()).andReturn();
    return csrf(page.getResponse().getContentAsString());
  }

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    if (!matcher.find()) throw new IllegalStateException("csrf");
    return matcher.group(1);
  }
}
