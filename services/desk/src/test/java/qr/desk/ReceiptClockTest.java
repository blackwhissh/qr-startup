package qr.desk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-receipt;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class ReceiptClockTest {
  @Autowired private InboxStore inbox;
  @Autowired private MockMvc mockMvc;

  @Test
  void overdueWorkEscalatesOnceAndResolutionStopsRetries() throws Exception {
    Instant start = Instant.parse("2026-12-19T10:00:00Z");
    inbox.sync(
        "cafe",
        List.of(
            Map.of(
                "id", "reqclock0000001",
                "kind", "help",
                "placementId", "cccccccccccc",
                "createdAt", start.toEpochMilli()),
            Map.of(
                "id", "reqclock0000002",
                "kind", "bill",
                "placementId", "cccccccccccc",
                "createdAt", start.toEpochMilli())),
        start);
    Instant due = start.plusMillis(InboxStore.DEADLINE_MS);
    assertEquals(2, inbox.escalateOverdue(due));
    Long first = inbox.escalatedAt("reqclock0000001");
    assertNotNull(first);
    assertEquals(0, inbox.escalateOverdue(due.plusSeconds(30)));
    assertEquals(first, inbox.escalatedAt("reqclock0000001"));

    inbox.markNotifyFailed("cafe");
    int attempts = inbox.notifyAttempts("reqclock0000001");
    inbox.resolve("cafe", "reqclock0000001");
    inbox.retryNotifications("cafe");
    inbox.markNotifyFailed("cafe");
    assertEquals(attempts, inbox.notifyAttempts("reqclock0000001"));

    String token = inbox.list("cafe").getFirst().receiptToken();
    String otherToken = inbox.list("cafe").get(1).receiptToken();
    mockMvc
        .perform(get("/manage/receipt").param("token", token))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("Resolved")));
    mockMvc
        .perform(get("/manage/receipt").param("token", otherToken))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("bill")))
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("help"))))
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Resolved"))));
    mockMvc
        .perform(get("/manage/receipt").param("token", "not-this-guest-token"))
        .andExpect(status().isNotFound())
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("help"))));
    assertTrue(inbox.receipt(token).orElseThrow().resolved());
    assertFalse(inbox.receipt(otherToken).orElseThrow().resolved());
  }
}
