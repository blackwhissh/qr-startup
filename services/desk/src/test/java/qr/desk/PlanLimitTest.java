package qr.desk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-plans;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9",
      "karte.plan.trial.locations=1",
      "karte.plan.pro.locations=5",
      "karte.plan.starter.locations=1"
    })
@AutoConfigureMockMvc
class PlanLimitTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String HOME = "alpha-bistro";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;
  @Autowired private EntitlementService entitlements;

  @BeforeEach
  void seed() {
    if (accounts.findOwner(HOME).isEmpty()) {
      accounts.insertOwner("alpha@example.test", auth.hash("alpha-password-1"), HOME, "Alpha Bistro");
    }
    entitlements.startTrialIfMissing(HOME);
  }

  @Test
  void directCallsEnforceTrialDowngradeAndLocationLimit() throws Exception {
    MockHttpSession session = signIn();
    String token = csrf(session);

    mockMvc
        .perform(
            post("/api/locations")
                .session(session)
                .param("csrf", token)
                .param("slug", HOME)
                .param("location", "alpha-annex"))
        .andExpect(status().isConflict());

    entitlements.changePlan(HOME, "pro");
    mockMvc
        .perform(
            post("/api/locations")
                .session(session)
                .param("csrf", token)
                .param("slug", HOME)
                .param("location", "alpha-annex")
                .param("name", "Alpha Annex"))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            post("/api/billing/plan")
                .session(session)
                .param("csrf", token)
                .param("slug", HOME)
                .param("plan", "starter"))
        .andExpect(status().isBadRequest());

    entitlements.expireTrial(HOME, Instant.parse("2020-01-01T00:00:00Z"));
    mockMvc
        .perform(
            post("/api/locations")
                .session(session)
                .param("csrf", token)
                .param("slug", HOME)
                .param("location", "alpha-yard"))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(get("/api/billing/plan").session(session).param("slug", HOME))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.trialExpired").value(true))
        .andExpect(jsonPath("$.price").doesNotExist());
  }

  @Test
  void configuredLocationLimitNeedsNoPageChange() {
    assertEquals(1, new PlanCatalog(1, 14, 1, 5, 20).locationLimit("trial"));
    assertEquals(2, new PlanCatalog(2, 14, 1, 5, 20).locationLimit("trial"));
  }

  private String csrf(MockHttpSession session) throws Exception {
    MvcResult page = mockMvc.perform(get("/manage").session(session)).andExpect(status().isOk()).andReturn();
    Matcher matcher = CSRF.matcher(page.getResponse().getContentAsString());
    matcher.find();
    return matcher.group(1);
  }

  private MockHttpSession signIn() throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    Matcher matcher = CSRF.matcher(loginPage.getResponse().getContentAsString());
    matcher.find();
    MvcResult loggedIn =
        mockMvc
            .perform(
                post("/manage/login")
                    .session(preLogin)
                    .param("csrf", matcher.group(1))
                    .param("email", "alpha@example.test")
                    .param("password", "alpha-password-1"))
            .andExpect(status().isSeeOther())
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession(false);
  }
}
