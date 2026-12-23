package qr.desk;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-auth;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class ManageAuthGateTest {
  @Autowired private MockMvc mockMvc;

  @Autowired private AccountRepository accounts;

  @Test
  void demoObservationRequiresAnOperator() throws Exception {
    accounts.insertOwner("owner@example.test", "unused", "test-cafe", "Test café");
    MockHttpSession session = new MockHttpSession();
    Account owner = accounts.findOwner("test-cafe").orElseThrow();
    session.setAttribute(ManageAuth.ACCOUNT, owner.id());
    session.setAttribute(ManageAuth.SESSION_VERSION, owner.sessionVersion());
    for (String path : new String[]{"/manage/demo-activity", "/manage/demo-activity/data"}) {
      mockMvc.perform(get(path)).andExpect(status().is3xxRedirection());
      mockMvc.perform(get(path).session(session)).andExpect(status().isForbidden());
    }
  }

  @Test
  void analyticsApiRequiresSignIn() throws Exception {
    mockMvc.perform(get("/api/analytics/dashboard")).andExpect(status().isUnauthorized());
  }

  @Test
  void companiesApiRequiresSignIn() throws Exception {
    mockMvc.perform(get("/api/companies")).andExpect(status().isUnauthorized());
  }
}
