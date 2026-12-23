package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Optional;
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
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** QR-69: retries keep one checklist, and a missed task carries over once. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-checklist;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class ShiftChecklistTest {
  private static final String ORIGIN = "http://localhost";
  private static final String HOME = "shift-cafe";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private ManageAuth auth;
  @Autowired private MembershipRepository memberships;
  @Autowired private ChecklistStore checklists;

  @MockitoBean private CatalogClient catalog;

  @BeforeEach
  void seed() {
    when(catalog.findBySlug(org.mockito.ArgumentMatchers.anyString()))
        .thenAnswer(
            invocation -> {
              String slug = invocation.getArgument(0, String.class);
              if (HOME.equals(slug)) {
                return Optional.of(new Company(1, HOME, "Shift Cafe", "cafe", "Europe/Berlin", "de"));
              }
              return Optional.empty();
            });
  }

  @Test
  void retryKeepsOneListAndMissedTaskCarriesOnce() throws Exception {
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
        values ('shift-owner@example.test', ?, 'owner', ?, 'Shift Cafe', 1, 0, true)
        """,
        auth.hash("shift-password"),
        HOME);
    long owner = jdbc.queryForObject("select id from accounts where email = 'shift-owner@example.test'", Long.class);
    memberships.attachOwner(owner, HOME, "Shift Cafe");

    Instant morning = Instant.parse("2026-12-19T08:00:00Z");
    ChecklistStore.Checklist first = checklists.generate(HOME, "Europe/Berlin", morning);
    ChecklistStore.Checklist retry = checklists.generate(HOME, "Europe/Berlin", morning.plusSeconds(30));
    assertThat(retry.id()).isEqualTo(first.id());
    assertThat(retry.tasks()).hasSameSizeAs(first.tasks());
    assertThat(jdbc.queryForObject("select count(*) from shift_checklists where slug = ?", Integer.class, HOME)).isEqualTo(1);

    ChecklistStore.Task missed = first.tasks().getFirst();
    for (ChecklistStore.Task task : first.tasks()) {
      if (task.id() != missed.id()) checklists.complete(HOME, task.id());
    }

    Instant afternoon = Instant.parse("2026-12-19T15:30:00Z");
    ChecklistStore.Checklist closing = checklists.generate(HOME, "Europe/Berlin", afternoon);
    assertThat(closing.shift()).isEqualTo("closing");
    assertThat(closing.tasks()).extracting(ChecklistStore.Task::label).contains(missed.label());
    long carried =
        closing.tasks().stream().filter(task -> task.carried() && missed.label().equals(task.label())).count();
    assertThat(carried).isEqualTo(1);

    Instant nextMorning = Instant.parse("2026-12-20T08:00:00Z");
    ChecklistStore.Checklist next = checklists.generate(HOME, "Europe/Berlin", nextMorning);
    long again =
        next.tasks().stream().filter(task -> task.carried() && missed.label().equals(task.label())).count();
    assertThat(again).isZero();

    MockHttpSession session = signIn("shift-owner@example.test", "shift-password");
    String html =
        mockMvc
            .perform(get("/manage/checklist").session(session).param("slug", HOME))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(html).contains("Shift checklist");
    mockMvc.perform(get("/manage/checklist").session(session).param("slug", "other-cafe")).andExpect(status().isForbidden());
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
            .perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/manage/login")
                    .session(pre)
                    .header("Origin", ORIGIN)
                    .params(form))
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
