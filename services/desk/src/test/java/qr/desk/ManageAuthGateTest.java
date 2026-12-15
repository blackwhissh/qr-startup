package qr.desk;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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

  @Test
  void analyticsApiRequiresSignIn() throws Exception {
    mockMvc.perform(get("/api/analytics/dashboard")).andExpect(status().isUnauthorized());
  }

  @Test
  void companiesApiRequiresSignIn() throws Exception {
    mockMvc.perform(get("/api/companies")).andExpect(status().isUnauthorized());
  }
}
