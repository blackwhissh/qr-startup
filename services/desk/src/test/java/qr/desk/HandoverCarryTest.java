package qr.desk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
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
      "spring.datasource.url=jdbc:h2:mem:desk-carry;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class HandoverCarryTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String HOME = "alpha-bistro";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private HandoverStore handovers;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  @BeforeEach
  void seed() {
    if (accounts.findOwner(HOME).isEmpty()) {
      accounts.insertOwner("alpha@example.test", auth.hash("alpha-password-1"), HOME, "Alpha Bistro");
    }
    when(catalog.findBySlug(org.mockito.ArgumentMatchers.anyString()))
        .thenAnswer(
            invocation -> {
              String slug = invocation.getArgument(0, String.class);
              if (HOME.equals(slug)) {
                return Optional.of(new Company(1, HOME, "Alpha Bistro", "restaurant", "Europe/Berlin", "de"));
              }
              return Optional.empty();
            });
    when(analytics.assistRequests(HOME)).thenReturn(List.of());
  }

  @Test
  void twoShiftChangesKeepOneOpenNoteAndResolutionStopsCarryover() throws Exception {
    handovers.add(HOME, "stock", "Next shift", "Milk is low", "", "alpha@example.test", Instant.parse("2026-12-19T08:00:00Z"));
    long id = handovers.open(HOME).getFirst().id();

    MockHttpSession first = signIn();
    mockMvc
        .perform(get("/manage/handover").param("slug", HOME).session(first))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("Milk is low")));
    MockHttpSession second = signIn();
    mockMvc
        .perform(get("/manage/handover").param("slug", HOME).session(second))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("Milk is low")));
    assertEquals(1, handovers.open(HOME).size());

    String csrf = csrf(mockMvc.perform(get("/manage/handover").param("slug", HOME).session(second)).andReturn());
    mockMvc
        .perform(
            post("/manage/handover/ack")
                .session(second)
                .param("csrf", csrf)
                .param("slug", HOME)
                .param("noteId", Long.toString(id)))
        .andExpect(status().isSeeOther());
    Long acknowledged = handovers.acknowledgedAt(HOME, id);
    assertNotNull(acknowledged);
    handovers.acknowledge(HOME, id, "other@example.test", Instant.parse("2026-12-19T09:00:00Z"));
    assertEquals(acknowledged, handovers.acknowledgedAt(HOME, id));
    assertEquals(
        "alpha@example.test",
        jdbc.queryForObject("select acknowledged_by from handover_notes where id = ?", String.class, id));

    csrf = csrf(mockMvc.perform(get("/manage/handover").param("slug", HOME).session(second)).andReturn());
    mockMvc
        .perform(
            post("/manage/handover/resolve")
                .session(second)
                .param("csrf", csrf)
                .param("slug", HOME)
                .param("noteId", Long.toString(id)))
        .andExpect(status().isSeeOther());
    assertEquals(0, handovers.open(HOME).size());

    MockHttpSession next = signIn();
    String page =
        mockMvc
            .perform(get("/manage/handover").param("slug", HOME).session(next))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String open = page.substring(page.indexOf("Open notes"), page.indexOf("Closed notes"));
    org.junit.jupiter.api.Assertions.assertFalse(open.contains("Milk is low"));
    org.junit.jupiter.api.Assertions.assertTrue(page.contains("Closed notes"));
    org.junit.jupiter.api.Assertions.assertTrue(page.contains("Milk is low"));
  }

  private static String csrf(MvcResult page) throws Exception {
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
