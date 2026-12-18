package qr.content;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:content-routes;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "page.dir=../../page",
      "internal.token=test-internal-token"
    })
@AutoConfigureMockMvc
class BusinessPageControllerTest {
  @Autowired private MockMvc mockMvc;

  @Test
  void rootWithoutGuestParamsOpensBusiness() throws Exception {
    mockMvc
        .perform(get("/"))
        .andExpect(status().isOk())
        .andExpect(forwardedUrl("/business/index.html"));
  }

  @Test
  void rootWithGuestParamsOpensGuestCard() throws Exception {
    mockMvc
        .perform(get("/").param("brand", "cafe").param("entry", "menu"))
        .andExpect(status().isOk())
        .andExpect(forwardedUrl("/index.html"));
    mockMvc
        .perform(get("/").param("brand", "cafe").param("entry", "review").param("lang", "en"))
        .andExpect(status().isOk())
        .andExpect(forwardedUrl("/index.html"));
    mockMvc
        .perform(get("/").param("print", "cards").param("brand", "cafe"))
        .andExpect(status().isOk())
        .andExpect(forwardedUrl("/index.html"));
  }

  @Test
  void businessLocalesForward() throws Exception {
    mockMvc
        .perform(get("/business/"))
        .andExpect(status().isOk())
        .andExpect(forwardedUrl("/business/index.html"));
    mockMvc
        .perform(get("/business/en/"))
        .andExpect(status().isOk())
        .andExpect(forwardedUrl("/business/en/index.html"));
  }
}
