package qr.analytics;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:analytics-assist;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "internal.token=test-internal-token"
    })
@AutoConfigureMockMvc
class AssistRequestTest {
  @Autowired private MockMvc mockMvc;
  @Autowired private AssistStore store;
  @MockitoBean private ServiceLookup services;

  @BeforeEach
  void openTable() {
    when(services.find(anyString(), anyString()))
        .thenReturn(
            new ServiceLookup.Status(
                true, false, true, "Service is closed. Call the venue if you need help.", "tel:+49"));
  }

  @Test
  void repeatedTapsCreateOneRequestAndClosedServiceReturnsFallback() throws Exception {
    String body =
        """
        {"brand":"cafe","placementId":"aaaaaaaaaaaa","kind":"help","requestId":"assist-help-0001"}
        """;
    mockMvc
        .perform(post("/api/assist").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("accepted"))
        .andExpect(jsonPath("$.duplicate").value(false));
    mockMvc
        .perform(post("/api/assist").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.duplicate").value(true));
    mockMvc
        .perform(
            post("/api/assist")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body.replace("assist-help-0001", "assist-help-0002")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.duplicate").value(true));
    org.junit.jupiter.api.Assertions.assertEquals(1, store.countOpen("cafe", "aaaaaaaaaaaa", "help"));

    when(services.find(anyString(), anyString()))
        .thenReturn(
            new ServiceLookup.Status(
                true, false, false, "Service is closed. Call the venue if you need help.", "tel:+49"));
    mockMvc
        .perform(
            post("/api/assist")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"brand":"cafe","placementId":"aaaaaaaaaaaa","kind":"bill","requestId":"assist-bill-0001"}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("closed"))
        .andExpect(jsonPath("$.fallback").value("Service is closed. Call the venue if you need help."));
    org.junit.jupiter.api.Assertions.assertEquals(0, store.countOpen("cafe", "aaaaaaaaaaaa", "bill"));

    mockMvc.perform(get("/internal/assist/cafe")).andExpect(status().isUnauthorized());
    mockMvc
        .perform(get("/internal/assist/cafe").header("X-Internal-Token", "test-internal-token"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1));
  }

  @Test
  void billCodesCannotSendTableRequests() throws Exception {
    when(services.find(anyString(), anyString()))
        .thenReturn(new ServiceLookup.Status(false, false, true, "", ""));
    mockMvc
        .perform(
            post("/api/assist")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"brand":"cafe","placementId":"bbbbbbbbbbbb","kind":"help","requestId":"assist-billcode-1"}
                    """))
        .andExpect(status().isBadRequest());
  }
}
