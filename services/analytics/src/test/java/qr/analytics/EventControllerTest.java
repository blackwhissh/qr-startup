package qr.analytics;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:analytics-events;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "internal.token=test-internal-token"
    })
@AutoConfigureMockMvc
class EventControllerTest {
  @Autowired private MockMvc mockMvc;

  @Test
  void countsDemoVisitsOnceAndKeepsReportPrivate() throws Exception {
    String event = """
        {"run":"643fd502-14dc-4682-a9cb-0935506421aa","seq":1,"step":1,"action":"enter","lang":"en"}
        """;
    for (int attempt = 0; attempt < 2; attempt++) {
      mockMvc.perform(post("/api/demo/events").contentType(MediaType.APPLICATION_JSON).content(event))
          .andExpect(status().isNoContent());
    }
    mockMvc.perform(post("/api/demo/events").contentType(MediaType.APPLICATION_JSON)
        .content(event.replace("enter", "submit-review"))).andExpect(status().isBadRequest());
    mockMvc.perform(get("/internal/demo/report")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/internal/demo/report").header("X-Internal-Token", "test-internal-token"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.visits").value(1))
        .andExpect(jsonPath("$.log.length()").value(1))
        .andExpect(jsonPath("$.reach[0].visits").value(1));
  }

  @Test
  void rejectsMalformedEvent() throws Exception {
    mockMvc
        .perform(
            post("/api/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"brand":"BAD","entry":"menu","kind":"scan","target":"","lang":"de","device":"phone","visitor":"visitor-1"}
                    """))
        .andExpect(status().isBadRequest());
  }

  @Test
  void rejectsUnknownBrand() throws Exception {
    mockMvc
        .perform(
            post("/api/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"brand":"no-such-brand","entry":"menu","kind":"scan","target":"","lang":"de","device":"phone","visitor":"visitor-12"}
                    """))
        .andExpect(status().isBadRequest());
  }

  @Test
  void acceptsValidScanForSeededCafe() throws Exception {
    mockMvc
        .perform(
            post("/api/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"brand":"cafe","entry":"menu","kind":"scan","target":"","lang":"de","device":"phone","visitor":"visitor-ok-1"}
                    """))
        .andExpect(status().isNoContent());
  }

  @Test
  void keepsPlacementIdOnARegisteredScan() throws Exception {
    mockMvc
        .perform(
            post("/api/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"brand":"cafe","entry":"menu","kind":"scan","target":"","lang":"de","device":"phone","visitor":"visitor-ok-2","placementId":"aabbccddeeff"}
                    """))
        .andExpect(status().isNoContent());
    mockMvc
        .perform(
            post("/api/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"brand":"cafe","entry":"menu","kind":"scan","target":"","lang":"de","device":"phone","visitor":"visitor-ok-3","placementId":"BAD ID"}
                    """))
        .andExpect(status().isBadRequest());
  }
}
