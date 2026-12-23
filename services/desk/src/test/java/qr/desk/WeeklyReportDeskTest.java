package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** QR-66: the weekly page shows inspect for a quiet code and does not call it broken. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-weekly;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class WeeklyReportDeskTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final String ORIGIN = "http://localhost";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;
  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  @Test
  void weeklyPageMarksQuietCodeInspect() throws Exception {
    if (accounts.findOwner("weekly-cafe").isEmpty()) {
      accounts.insertOwner("weekly@example.test", auth.hash("weekly-password"), "weekly-cafe", "Weekly Cafe");
    }
    when(catalog.findBySlug("weekly-cafe"))
        .thenReturn(
            Optional.of(new Company(1, "weekly-cafe", "Weekly Cafe", "cafe", "Europe/Berlin", "de")));
    Map<String, Object> quiet = new LinkedHashMap<>();
    quiet.put("placementId", "bbbbbbbbbbbb");
    quiet.put("label", "Table 9");
    quiet.put("opens", 0);
    quiet.put("actions", 0);
    quiet.put("health", "inspect");
    Map<String, Object> report = new LinkedHashMap<>();
    report.put("from", "2026-12-13");
    report.put("to", "2026-12-19");
    report.put("qualifiedActions", 2);
    report.put("itemOpens", List.of(Map.of("itemId", "soup", "opens", 1)));
    report.put("placements", List.of(quiet));
    when(analytics.weekly("weekly-cafe")).thenReturn(report);

    MockHttpSession session = signIn();
    String html =
        mockMvc
            .perform(get("/manage/weekly").session(session).param("slug", "weekly-cafe"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(html).contains("soup").contains("inspect").contains("Qualified actions: 2");
    assertThat(html.toLowerCase()).doesNotContain("broken");
    mockMvc
        .perform(get("/manage/weekly").session(session).param("slug", "other-cafe"))
        .andExpect(status().isForbidden());
  }

  private MockHttpSession signIn() throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    MockHttpSession pre = (MockHttpSession) loginPage.getRequest().getSession(true);
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("csrf", csrf(loginPage.getResponse().getContentAsString()));
    form.add("email", "weekly@example.test");
    form.add("password", "weekly-password");
    MvcResult logged =
        mockMvc
            .perform(post("/manage/login").session(pre).header("Origin", ORIGIN).params(form))
            .andExpect(status().is3xxRedirection())
            .andReturn();
    return (MockHttpSession) logged.getRequest().getSession(false);
  }

  private static String csrf(String html) {
    Matcher matcher = CSRF.matcher(html);
    if (!matcher.find()) throw new IllegalStateException("csrf");
    return matcher.group(1);
  }
}
