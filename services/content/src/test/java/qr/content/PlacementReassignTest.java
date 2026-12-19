package qr.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** QR-36: reassignment raises the revision and changes the live destination. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:content-reassign;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "page.dir=../../page",
      "internal.token=test-internal-token"
    })
@AutoConfigureMockMvc
class PlacementReassignTest {
  @Autowired private MockMvc mockMvc;

  @Test
  void reassignmentKeepsTheCodeAndMovesTheDestination() throws Exception {
    MvcResult created =
        mockMvc
            .perform(
                post("/internal/placements/cafe")
                    .header("X-Internal-Token", "test-internal-token")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"kind\":\"table\",\"campaign\":\"lunch\",\"label\":\"Table 1\"}"))
            .andExpect(status().isOk())
            .andReturn();
    String id = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
    assertEquals(1, (Integer) JsonPath.read(created.getResponse().getContentAsString(), "$.revision"));

    MvcResult moved =
        mockMvc
            .perform(
                post("/internal/placements/cafe/" + id + "/reassign")
                    .header("X-Internal-Token", "test-internal-token")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"kind\":\"bill\",\"campaign\":\"dinner\",\"label\":\"Bill\"}"))
            .andExpect(status().isOk())
            .andReturn();
    assertEquals(2, (Integer) JsonPath.read(moved.getResponse().getContentAsString(), "$.revision"));
    assertEquals("Bill", JsonPath.read(moved.getResponse().getContentAsString(), "$.label"));
    mockMvc
        .perform(get("/q/" + id))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", "/?brand=cafe&entry=review&placement=" + id));
    mockMvc
        .perform(get("/internal/placement-codes/" + id).header("X-Internal-Token", "test-internal-token"))
        .andExpect(status().isOk());
    assertTrue(id.matches("[a-z0-9]{12}"));
  }
}
