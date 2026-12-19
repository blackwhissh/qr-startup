package qr.desk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-billing;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9",
      "karte.billing.webhook-secret=test-billing-webhook",
      "karte.billing.grace.days=3"
    })
@AutoConfigureMockMvc
class SubscriptionWebhookTest {
  private static final String HOME = "alpha-bistro";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;
  @Autowired private EntitlementService entitlements;
  @Autowired private SubscriptionService subscriptions;
  @Autowired private JdbcTemplate jdbc;

  @BeforeEach
  void seed() {
    if (accounts.findOwner(HOME).isEmpty()) {
      accounts.insertOwner("alpha@example.test", auth.hash("alpha-password-1"), HOME, "Alpha Bistro");
    }
    entitlements.startTrialIfMissing(HOME);
    jdbc.update("delete from subscription_events");
    jdbc.update(
        """
        update organization_plans
        set plan = 'trial', status = 'active', billing_interval = null, period_end = null,
            grace_until = null, last_event_at = null,
            trial_ends_at = ?
        where organization_id = (select organization_id from locations where slug = ?)
        """,
        Instant.now().toEpochMilli() + 86_400_000L,
        HOME);
  }

  @Test
  void forgedDuplicateAndOlderEventsCannotGrantAccess() throws Exception {
    String checkout = fixture("billing/checkout-monthly.json", "evt_live_monthly", Instant.now().toEpochMilli());
    mockMvc
        .perform(
            post("/api/billing/webhook")
                .contentType("application/json")
                .header("X-Karte-Signature", "00")
                .content(checkout))
        .andExpect(status().isUnauthorized());
    assertEquals("trial", entitlements.planFor(HOME).name());

    send(checkout).andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("applied"));
    assertEquals("starter", entitlements.planFor(HOME).name());
    assertEquals("active", entitlements.planFor(HOME).status());

    send(checkout).andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("duplicate"));
    assertEquals("starter", entitlements.planFor(HOME).name());

    String annual = fixture("billing/checkout-annual.json", "evt_live_annual", Instant.now().toEpochMilli() + 10);
    send(annual).andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("applied"));
    assertEquals("pro", entitlements.planFor(HOME).name());

    String older = fixture("billing/checkout-monthly.json", "evt_older_monthly", Instant.now().toEpochMilli() - 60_000);
    send(older).andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("ignored"));
    assertEquals("pro", entitlements.planFor(HOME).name());

    send(fixture("billing/renewal.json", "evt_live_renewal", Instant.now().toEpochMilli() + 20))
        .andExpect(status().isOk());
    send(fixture("billing/change.json", "evt_live_change", Instant.now().toEpochMilli() + 30))
        .andExpect(status().isOk());
    assertEquals("pro", entitlements.planFor(HOME).name());
  }

  @Test
  void cancellationAndFailedRenewalFollowGrace() throws Exception {
    long now = Instant.now().toEpochMilli();
    send(fixture("billing/checkout-monthly.json", "evt_grace_checkout", now)).andExpect(status().isOk());
    send(fixture("billing/renewal-failed.json", "evt_grace_failed", now + 5)).andExpect(status().isOk());
    assertEquals("past_due", entitlements.planFor(HOME).status());
    assertFalse(entitlements.expired(HOME));

    jdbc.update(
        "update organization_plans set grace_until = ? where organization_id = (select organization_id from locations where slug = ?)",
        now - 1,
        HOME);
    assertTrue(entitlements.expired(HOME));

    send(fixture("billing/renewal.json", "evt_grace_renew", now + 10)).andExpect(status().isOk());
    assertFalse(entitlements.expired(HOME));
    send(fixture("billing/cancel.json", "evt_grace_cancel", now + 20)).andExpect(status().isOk());
    assertEquals("cancelled", entitlements.planFor(HOME).status());
    assertFalse(entitlements.expired(HOME));
    jdbc.update(
        "update organization_plans set grace_until = ? where organization_id = (select organization_id from locations where slug = ?)",
        now - 1,
        HOME);
    assertTrue(entitlements.expired(HOME));
  }

  private org.springframework.test.web.servlet.ResultActions send(String body) throws Exception {
    return mockMvc.perform(
        post("/api/billing/webhook")
            .contentType("application/json")
            .header("X-Karte-Signature", subscriptions.sign(body))
            .content(body));
  }

  private static String fixture(String path, String id, long occurredAt) throws Exception {
    String raw = new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8).trim();
    return raw.replaceAll("\"id\":\"[^\"]+\"", "\"id\":\"" + id + "\"")
        .replaceAll("\"occurredAt\":[0-9]+", "\"occurredAt\":" + occurredAt);
  }
}
