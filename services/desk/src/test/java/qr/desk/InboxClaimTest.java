package qr.desk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-inbox;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class InboxClaimTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String HOME = "alpha-bistro";
  private static final String OTHER = "beta-bakery";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private InboxStore inbox;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  @BeforeEach
  void seed() {
    if (accounts.findOwner(HOME).isEmpty()) {
      accounts.insertOwner("alpha@example.test", auth.hash("alpha-password-1"), HOME, "Alpha Bistro");
    }
    if (accounts.findOwner(OTHER).isEmpty()) {
      accounts.insertOwner("beta@example.test", auth.hash("beta-password-1"), OTHER, "Beta Bakery");
    }
    when(catalog.findBySlug(org.mockito.ArgumentMatchers.anyString()))
        .thenAnswer(
            invocation -> {
              String slug = invocation.getArgument(0, String.class);
              if (HOME.equals(slug)) {
                return Optional.of(new Company(1, HOME, "Alpha Bistro", "restaurant", "Europe/Berlin", "de"));
              }
              if (OTHER.equals(slug)) {
                return Optional.of(new Company(2, OTHER, "Beta Bakery", "bakery", "Europe/Berlin", "de"));
              }
              return Optional.empty();
            });
    when(analytics.assistRequests(HOME))
        .thenReturn(List.of(Map.of("id", "reqhelp00000002", "kind", "help", "placementId", "bbbbbbbbbbbb")));
    when(analytics.assistRequests(OTHER)).thenReturn(List.of());
  }

  @Test
  void outageRecoveryKeepsOneRowAndConcurrentClaimsKeepOneAssignee() throws Exception {
    MockHttpSession home = signIn("alpha@example.test", "alpha-password-1");
    mockMvc
        .perform(get("/manage/assist").param("slug", HOME).param("outage", "1").session(home))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("could not be refreshed")));
    mockMvc.perform(get("/manage/assist").param("slug", HOME).session(home)).andExpect(status().isOk());
    mockMvc.perform(get("/manage/assist").param("slug", HOME).session(home)).andExpect(status().isOk());
    assertEquals(1, inbox.count(HOME));

    CountDownLatch start = new CountDownLatch(1);
    AtomicInteger wins = new AtomicInteger();
    Thread first = new Thread(() -> claim(start, wins, "one@example.test"));
    Thread second = new Thread(() -> claim(start, wins, "two@example.test"));
    first.start();
    second.start();
    start.countDown();
    first.join();
    second.join();
    assertEquals(1, wins.get());
    String assignee = inbox.assignee(HOME, "reqhelp00000002");
    org.junit.jupiter.api.Assertions.assertTrue(
        "one@example.test".equals(assignee) || "two@example.test".equals(assignee));

    MockHttpSession other = signIn("beta@example.test", "beta-password-1");
    mockMvc
        .perform(get("/manage/assist").param("slug", HOME).session(other))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(get("/manage/assist").param("slug", OTHER).session(other))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("bbbbbbbbbbbb"))));
  }

  private void claim(CountDownLatch start, AtomicInteger wins, String email) {
    try {
      start.await();
      if (inbox.claim(HOME, "reqhelp00000002", email)) wins.incrementAndGet();
    } catch (InterruptedException error) {
      Thread.currentThread().interrupt();
    }
  }

  private MockHttpSession signIn(String email, String password) throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    Matcher matcher = CSRF.matcher(loginPage.getResponse().getContentAsString());
    matcher.find();
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    MvcResult loggedIn =
        mockMvc
            .perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/manage/login")
                    .session(preLogin)
                    .param("csrf", matcher.group(1))
                    .param("email", email)
                    .param("password", password))
            .andExpect(status().isSeeOther())
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession(false);
  }
}
