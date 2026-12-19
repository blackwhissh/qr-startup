package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

/** QR-57: interrupted onboarding resumes privately and a repeat submit keeps one organization. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-onboarding;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class OnboardingProgressTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String ORIGIN = "http://localhost";

  @Autowired private MockMvc mockMvc;
  @Autowired private TestMailAdapter mail;
  @Autowired private JdbcTemplate jdbc;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  @Test
  void interruptedFlowResumesPrivatelyAndDuplicateSubmitKeepsOneOrganization() throws Exception {
    when(catalog.create(any()))
        .thenReturn(new CatalogClient.Created("harbor-cafe", "Harbor Cafe", "cafe", "Europe/Berlin", "de", ""));

    MockHttpSession signupSession = new MockHttpSession();
    String signupHtml =
        mockMvc.perform(get("/manage/signup").session(signupSession)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    MultiValueMap<String, String> signup = new LinkedMultiValueMap<>();
    signup.add("csrf", csrf(signupHtml));
    signup.add("email", "harbor@example.test");
    signup.add("password", "harbor-password");
    mockMvc
        .perform(post("/manage/signup").session(signupSession).header("Origin", ORIGIN).params(signup))
        .andExpect(status().isOk());

    MockHttpSession beforeVerify = new MockHttpSession();
    String loginHtml =
        mockMvc.perform(get("/manage").session(beforeVerify)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    MultiValueMap<String, String> early = loginForm(loginHtml, "harbor@example.test");
    mockMvc
        .perform(post("/manage/login").session(beforeVerify).header("Origin", ORIGIN).params(early))
        .andExpect(redirectedUrl("/manage?error=1"));

    TestMailAdapter.Message message = mail.lastTo("harbor@example.test");
    assertThat(message).isNotNull();
    String token = message.body().substring(message.body().indexOf("token=") + 6);
    mockMvc.perform(get("/manage/verify").param("token", token)).andExpect(status().isOk());

    MockHttpSession session = signIn("harbor@example.test");
    mockMvc.perform(get("/manage").session(session)).andExpect(redirectedUrl("/manage/onboarding"));
    save(session, "businessType", "cafe");
    mockMvc.perform(post("/manage/logout").session(session).header("Origin", ORIGIN).param("csrf", csrf(page(session, "/manage/onboarding"))));

    MockHttpSession resumed = signIn("harbor@example.test");
    String profile = page(resumed, "/manage/onboarding");
    assertThat(profile).contains("Step: profile").contains("Only this signed-in account");

    createOther("other@example.test");
    MockHttpSession other = signIn("other@example.test");
    String otherPage = page(other, "/manage/onboarding");
    assertThat(otherPage).contains("Step: type").doesNotContain("Harbor Cafe");

    save(
        resumed,
        "businessName",
        "Harbor Cafe",
        "city",
        "Berlin",
        "phone",
        "030 5550101",
        "description",
        "Harbor coffee for guests nearby.");
    save(resumed, "menuNote", "Coffee and cake");
    save(resumed, "hoursNote", "Mon-Sat 08:00-18:00");
    save(resumed, "trial", "1");
    MultiValueMap<String, String> repeat = new LinkedMultiValueMap<>();
    repeat.add("csrf", String.valueOf(resumed.getAttribute("csrf")));
    repeat.add("trial", "1");
    mockMvc
        .perform(post("/manage/onboarding").session(resumed).header("Origin", ORIGIN).params(repeat))
        .andExpect(status().is3xxRedirection());

    String done = page(resumed, "/manage/onboarding");
    assertThat(done).contains("harbor-cafe");
    verify(catalog, times(1)).create(any());
    assertThat(jdbc.queryForObject("select count(*) from organizations where slug = 'harbor-cafe'", Integer.class)).isEqualTo(1);
  }

  private void createOther(String email) throws Exception {
    MockHttpSession session = new MockHttpSession();
    String html = mockMvc.perform(get("/manage/signup").session(session)).andReturn().getResponse().getContentAsString();
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf(html));
    form.add("email", email);
    form.add("password", "other-password-1");
    mockMvc.perform(post("/manage/signup").session(session).header("Origin", ORIGIN).params(form));
    TestMailAdapter.Message message = mail.lastTo(email);
    String token = message.body().substring(message.body().indexOf("token=") + 6);
    mockMvc.perform(get("/manage/verify").param("token", token)).andExpect(status().isOk());
  }

  private MockHttpSession signIn(String email) throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    MultiValueMap<String, String> form = loginForm(loginPage.getResponse().getContentAsString(), email);
    MvcResult loggedIn =
        mockMvc
            .perform(post("/manage/login").session(preLogin).header("Origin", ORIGIN).params(form))
            .andExpect(redirectedUrl("/manage"))
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession(false);
  }

  private static MultiValueMap<String, String> loginForm(String html, String email) {
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf(html));
    form.add("email", email);
    form.add("password", email.startsWith("other") ? "other-password-1" : "harbor-password");
    return form;
  }

  private void save(MockHttpSession session, String... pairs) throws Exception {
    String html = page(session, "/manage/onboarding");
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf(html));
    for (int i = 0; i < pairs.length; i += 2) form.add(pairs[i], pairs[i + 1]);
    mockMvc
        .perform(post("/manage/onboarding").session(session).header("Origin", ORIGIN).params(form))
        .andExpect(status().is3xxRedirection());
  }

  private String page(MockHttpSession session, String path) throws Exception {
    return mockMvc.perform(get(path).session(session)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
  }

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    assertThat(matcher.find()).isTrue();
    return matcher.group(1);
  }
}
