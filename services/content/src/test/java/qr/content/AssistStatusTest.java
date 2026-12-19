package qr.content;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:content-assist;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "page.dir=../../page",
      "internal.token=test-internal-token"
    })
@AutoConfigureMockMvc
class AssistStatusTest {
  @Autowired private MockMvc mockMvc;

  @Test
  void onlyAnOpenTableCodeIsStaffed() throws Exception {
    String table = create("table", "Table assist");
    String bill = create("bill", "Bill assist");
    mockMvc
        .perform(
            get("/internal/service/cafe")
                .param("placement", table)
                .header("X-Internal-Token", "test-internal-token"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.table").value(true))
        .andExpect(jsonPath("$.fallback").value("Service is closed. Call the venue if you need help."));
    mockMvc
        .perform(
            get("/internal/service/cafe")
                .param("placement", bill)
                .header("X-Internal-Token", "test-internal-token"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.table").value(false));
    mockMvc
        .perform(get("/internal/service/cafe").param("placement", table))
        .andExpect(status().isUnauthorized());
  }

  private String create(String kind, String label) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/internal/placements/cafe")
                    .header("X-Internal-Token", "test-internal-token")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"kind\":\"" + kind + "\",\"campaign\":\"lunch\",\"label\":\"" + label + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
    return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
  }
}
