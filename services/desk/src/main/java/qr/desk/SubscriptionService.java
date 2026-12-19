package qr.desk;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class SubscriptionService {
  private final JdbcTemplate jdbc;
  private final PlanCatalog plans;
  private final JsonMapper mapper = JsonMapper.builder().build();
  private final String secret;
  private final int graceDays;

  public SubscriptionService(
      JdbcTemplate jdbc,
      PlanCatalog plans,
      @Value("${karte.billing.webhook-secret:dev-billing-webhook}") String secret,
      @Value("${karte.billing.grace.days:3}") int graceDays) {
    this.jdbc = jdbc;
    this.plans = plans;
    this.secret = secret;
    this.graceDays = graceDays;
  }

  public boolean signatureOk(String body, String signature) {
    if (body == null || signature == null || secret == null || secret.isBlank()) return false;
    String expected = sign(body);
    return MessageDigest.isEqual(
        expected.getBytes(StandardCharsets.UTF_8), signature.trim().getBytes(StandardCharsets.UTF_8));
  }

  public String sign(String body) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception ex) {
      throw new IllegalStateException("Could not sign the billing event.", ex);
    }
  }

  public ApplyResult apply(String body) {
    JsonNode event;
    try {
      event = mapper.readTree(body);
    } catch (Exception ex) {
      return new ApplyResult(false, "The event could not be read.");
    }
    String id = text(event, "id");
    String type = text(event, "type");
    String slug = text(event, "slug");
    long occurredAt = event.path("occurredAt").asLong(0);
    if (id.isBlank() || type.isBlank() || slug.isBlank() || occurredAt <= 0) {
      return new ApplyResult(false, "The event is incomplete.");
    }
    Long organizationId = organizationId(slug);
    if (organizationId == null) return new ApplyResult(false, "Unknown business.");
    Integer seen =
        jdbc.queryForObject(
            "select count(*) from subscription_events where event_id = ?", Integer.class, id);
    if (seen != null && seen > 0) return new ApplyResult(true, "duplicate");
    Long last = null;
    for (Long value :
        jdbc.query(
            "select last_event_at from organization_plans where organization_id = ?",
            (rs, row) -> {
              long stored = rs.getLong(1);
              return rs.wasNull() ? null : stored;
            },
            organizationId)) {
      last = value;
    }
    boolean older = last != null && occurredAt < last;
    boolean applied = !older && applyChange(organizationId, type, event, occurredAt);
    jdbc.update(
        """
        insert into subscription_events (event_id, organization_id, kind, occurred_at, applied)
        values (?, ?, ?, ?, ?)
        """,
        id,
        organizationId,
        type,
        occurredAt,
        applied);
    if (applied) {
      jdbc.update(
          "update organization_plans set last_event_at = ? where organization_id = ?",
          occurredAt,
          organizationId);
      recordInvoice(organizationId, id, type, event, occurredAt);
    }
    return new ApplyResult(true, applied ? "applied" : "ignored");
  }

  private void recordInvoice(long organizationId, String eventId, String type, JsonNode event, long occurredAt) {
    if (!event.has("total")) return;
    String status =
        "renewal.failed".equals(type) ? "failed" : "paid";
    if (!"checkout.completed".equals(type)
        && !"renewal.succeeded".equals(type)
        && !"renewal.failed".equals(type)) {
      return;
    }
    jdbc.update(
        """
        insert into invoices
          (id, organization_id, currency, subtotal, tax, total, tax_name, status, issued_at, billing_interval, kind)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        eventId,
        organizationId,
        text(event, "currency").isBlank() ? "EUR" : text(event, "currency"),
        event.path("subtotal").asLong(0),
        event.path("tax").asLong(0),
        event.path("total").asLong(0),
        text(event, "taxName").isBlank() ? "VAT" : text(event, "taxName"),
        status,
        occurredAt,
        "annual".equals(text(event, "interval")) ? "annual" : "monthly",
        type);
  }

  public List<Invoice> invoices(String locationSlug) {
    Long organizationId = organizationId(locationSlug);
    if (organizationId == null) return List.of();
    return jdbc.query(
        """
        select id, currency, subtotal, tax, total, tax_name, status, issued_at
        from invoices where organization_id = ?
        order by issued_at desc
        """,
        (rs, row) ->
            new Invoice(
                rs.getString("id"),
                rs.getString("currency"),
                rs.getLong("subtotal"),
                rs.getLong("tax"),
                rs.getLong("total"),
                rs.getString("tax_name"),
                rs.getString("status"),
                rs.getLong("issued_at")),
        organizationId);
  }

  public record Invoice(
      String id,
      String currency,
      long subtotal,
      long tax,
      long total,
      String taxName,
      String status,
      long issuedAt) {}

  private boolean applyChange(long organizationId, String type, JsonNode event, long occurredAt) {
    return switch (type) {
      case "checkout.completed", "subscription.changed", "renewal.succeeded" -> grant(organizationId, event, occurredAt);
      case "renewal.failed" -> grace(organizationId, "past_due", occurredAt);
      case "subscription.cancelled" -> grace(organizationId, "cancelled", occurredAt);
      default -> false;
    };
  }

  private boolean grant(long organizationId, JsonNode event, long occurredAt) {
    String plan = plans.normalize(text(event, "plan"));
    if (!plans.known(plan) || "trial".equals(plan)) return false;
    String interval = text(event, "interval");
    if (!"monthly".equals(interval) && !"annual".equals(interval)) interval = "monthly";
    long period = "annual".equals(interval) ? 365L : 30L;
    long periodEnd = occurredAt + period * 24L * 60L * 60L * 1000L;
    jdbc.update(
        """
        update organization_plans
        set plan = ?, status = 'active', billing_interval = ?, period_end = ?,
            grace_until = null, trial_ends_at = null, updated_at = ?
        where organization_id = ?
        """,
        plan,
        interval,
        periodEnd,
        Instant.now().toEpochMilli(),
        organizationId);
    return true;
  }

  private boolean grace(long organizationId, String status, long occurredAt) {
    long until = occurredAt + graceDays * 24L * 60L * 60L * 1000L;
    jdbc.update(
        """
        update organization_plans
        set status = ?, grace_until = ?, updated_at = ?
        where organization_id = ?
        """,
        status,
        until,
        Instant.now().toEpochMilli(),
        organizationId);
    return true;
  }

  private Long organizationId(String slug) {
    List<Long> rows =
        jdbc.query(
            "select organization_id from locations where slug = ?",
            (rs, row) -> rs.getLong(1),
            slug);
    return rows.stream().findFirst().orElse(null);
  }

  private static String text(JsonNode event, String field) {
    JsonNode value = event.get(field);
    return value == null || value.isNull() ? "" : value.asText("").trim();
  }

  public record ApplyResult(boolean accepted, String outcome) {}
}
