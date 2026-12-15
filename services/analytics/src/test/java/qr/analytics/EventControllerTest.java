package qr.analytics;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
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
}
