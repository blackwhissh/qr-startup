package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

/** QR-70: a public scan hides records, and a staff report creates one incident. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-equipment;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class EquipmentGuardianTest {
  private static final String ORIGIN = "http://localhost";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private ManageAuth auth;
  @Autowired private MembershipRepository memberships;
  @Autowired private EquipmentStore equipment;

  @MockitoBean private CatalogClient catalog;

  @BeforeEach
  void seedCatalog() {
    when(catalog.findBySlug(org.mockito.ArgumentMatchers.anyString()))
        .thenAnswer(
            invocation -> {
              String slug = invocation.getArgument(0, String.class);
              if ("equip-cafe".equals(slug)) {
                return Optional.of(new Company(1, "equip-cafe", "Equip Cafe", "cafe", "Europe/Berlin", "de"));
              }
              return Optional.empty();
            });
  }

  @Test
  void publicScanHidesRecordsAndStaffReportCreatesOneIncident() throws Exception {
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
        values ('equip-owner@example.test', ?, 'owner', 'equip-cafe', 'Equip Cafe', 1, 0, true)
        """,
        auth.hash("equip-password"));
    long owner = jdbc.queryForObject("select id from accounts where email = 'equip-owner@example.test'", Long.class);
    memberships.attachOwner(owner, "equip-cafe", "Equip Cafe");
    EquipmentStore.Label label = equipment.createLabel("equip-cafe", "Walk-in fridge");
    long due = System.currentTimeMillis() + 86_400_000L;
    EquipmentStore.Incident first = equipment.report("equip-cafe", label.token(), "Door seal torn", due);
    EquipmentStore.Incident again = equipment.report("equip-cafe", label.token(), "Door seal torn", due);
    assertThat(again.id()).isEqualTo(first.id());
    assertThat(first.dueAt()).isEqualTo(due);
    assertThat(jdbc.queryForObject("select count(*) from equipment_incidents where slug = 'equip-cafe'", Integer.class))
        .isEqualTo(1);

    String publicHtml =
        mockMvc
            .perform(get("/equipment/" + label.token()))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(publicHtml)
        .contains("This scan does not show equipment records.")
        .doesNotContain("Walk-in fridge")
        .doesNotContain("Door seal torn");

    MockHttpSession session = signIn("equip-owner@example.test", "equip-password");
    String manage =
        mockMvc
            .perform(get("/manage/equipment").session(session).param("slug", "equip-cafe").param("token", label.token()))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String dueDay = java.time.Instant.ofEpochMilli(due).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString();
    assertThat(manage).contains("Walk-in fridge").contains("Door seal torn").contains("due " + dueDay);
    mockMvc
        .perform(get("/manage/equipment").session(session).param("slug", "other-cafe"))
        .andExpect(status().isForbidden());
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
