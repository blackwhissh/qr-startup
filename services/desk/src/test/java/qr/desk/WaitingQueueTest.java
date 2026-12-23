package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** QR-72: guests see their own position, cancel advances the queue, service expires the token. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-queue;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class WaitingQueueTest {
  @Autowired private MockMvc mockMvc;
  @Autowired private QueueStore queue;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void guestSeesOwnPositionCancelAdvancesAndServiceExpires() throws Exception {
    QueueStore.Ticket first = queue.join("queue-cafe");
    QueueStore.Ticket second = queue.join("queue-cafe");
    assertThat(queue.view("queue-cafe", second.token()).position()).isEqualTo(2);

    String guest =
        mockMvc
            .perform(get("/queue/queue-cafe/" + second.token()))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(guest).contains("Your position is 2.").contains("about 10 minutes").doesNotContain(first.token());

    mockMvc
        .perform(post("/queue/queue-cafe/" + first.token() + "/cancel"))
        .andExpect(status().is3xxRedirection());
    assertThat(queue.view("queue-cafe", second.token()).position()).isEqualTo(1);

    queue.serve("queue-cafe", second.token());
    String expired =
        mockMvc
            .perform(get("/queue/queue-cafe/" + second.token()))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(expired).contains("expired after service").doesNotContain("Your position");
    assertThat(jdbc.queryForObject("select state from queue_tokens where token = ?", String.class, second.token()))
        .isEqualTo("served");

    MvcResult joined =
        mockMvc
            .perform(post("/queue/queue-cafe/join"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrlPattern("/queue/queue-cafe/*"))
            .andReturn();
    assertThat(joined.getResponse().getRedirectedUrl()).contains("/queue/queue-cafe/");
  }
}
