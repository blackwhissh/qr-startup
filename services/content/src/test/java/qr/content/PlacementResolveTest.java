package qr.content;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** QR-35: two table codes and one bill resolve on their own; pause and foreign changes have outcomes. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:content-placements;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "page.dir=../../page",
      "internal.token=test-internal-token"
    })
@AutoConfigureMockMvc
class PlacementResolveTest {
  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void twoTablesAndOneBillResolveIndependently() throws Exception {
    jdbc.update(
        """
        insert into companies (slug, name, category, timezone, locale)
        select 'other-cafe', 'Other Cafe', 'cafe', 'Europe/Berlin', 'de'
        where not exists (select 1 from companies where slug = 'other-cafe')
        """);
    String tableA = create("cafe", "table", "lunch", "Table 1");
    String tableB = create("cafe", "table", "lunch", "Table 2");
    String bill = create("cafe", "bill", "lunch", "Bill");

    mockMvc
        .perform(get("/q/" + tableA))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", "/?brand=cafe&entry=menu&placement=" + tableA));
    mockMvc
        .perform(get("/q/" + tableB))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", "/?brand=cafe&entry=menu&placement=" + tableB));
    mockMvc
        .perform(get("/q/" + bill))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", "/?brand=cafe&entry=review&placement=" + bill));

    mockMvc
        .perform(
            post("/internal/placements/other-cafe/" + tableA + "/pause")
                .header("X-Internal-Token", "test-internal-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"paused\":true}"))
        .andExpect(status().isBadRequest());
    mockMvc
        .perform(get("/q/" + tableA))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", "/?brand=cafe&entry=menu&placement=" + tableA));

    mockMvc
        .perform(
            post("/internal/placements/cafe/" + tableB + "/pause")
                .header("X-Internal-Token", "test-internal-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"paused\":true}"))
        .andExpect(status().isOk());
    mockMvc
        .perform(get("/q/" + tableB))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("This card is paused.")));
    mockMvc.perform(get("/q/" + bill)).andExpect(status().isFound());

    mockMvc
        .perform(get("/").param("brand", "cafe").param("entry", "menu"))
        .andExpect(status().isOk());
    mockMvc.perform(get("/q/not-a-code")).andExpect(status().isNotFound());
  }

  private String create(String slug, String kind, String campaign, String label) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/internal/placements/" + slug)
                    .header("X-Internal-Token", "test-internal-token")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"kind\":\""
                            + kind
                            + "\",\"campaign\":\""
                            + campaign
                            + "\",\"label\":\""
                            + label
                            + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
    return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
  }
}
