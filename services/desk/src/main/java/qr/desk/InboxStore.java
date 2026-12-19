package qr.desk;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class InboxStore {
  static final long DEADLINE_MS = 3 * 60_000L;
  private final JdbcTemplate jdbc;
  private final SecureRandom random = new SecureRandom();

  public InboxStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void sync(String slug, List<Map<String, Object>> requests) {
    sync(slug, requests, Instant.now());
  }

  public void sync(String slug, List<Map<String, Object>> requests, Instant now) {
    if (requests == null) return;
    for (Map<String, Object> request : requests) {
      String id = String.valueOf(request.getOrDefault("id", ""));
      if (id.isBlank() || "null".equals(id)) continue;
      Integer existing =
          jdbc.queryForObject(
              "select count(*) from assist_inbox where request_id = ?", Integer.class, id);
      if (existing != null && existing > 0) continue;
      String receipt = newReceipt();
      long created = createdAt(request, now);
      jdbc.update(
          """
          insert into assist_inbox
            (request_id, location_slug, placement_id, kind, assignee, acknowledged, notify_state, notify_attempts,
             created_at, due_at, escalated_at, resolved, receipt_hash, receipt_token)
          values (?, ?, ?, ?, null, false, 'pending', 0, ?, ?, null, false, ?, ?)
          """,
          id,
          slug,
          String.valueOf(request.getOrDefault("placementId", "")),
          String.valueOf(request.getOrDefault("kind", "")),
          created,
          created + DEADLINE_MS,
          hash(receipt),
          receipt);
    }
  }

  public List<Row> list(String slug) {
    return jdbc.query(
        """
        select request_id, placement_id, kind, assignee, acknowledged, notify_state, notify_attempts,
               due_at, escalated_at, resolved, receipt_token
        from assist_inbox where location_slug = ? order by created_at, request_id
        """,
        (rs, row) ->
            new Row(
                rs.getString("request_id"),
                rs.getString("placement_id"),
                rs.getString("kind"),
                rs.getString("assignee"),
                rs.getBoolean("acknowledged"),
                rs.getString("notify_state"),
                rs.getInt("notify_attempts"),
                rs.getLong("due_at"),
                rs.getObject("escalated_at") == null ? null : rs.getLong("escalated_at"),
                rs.getBoolean("resolved"),
                rs.getString("receipt_token")),
        slug);
  }

  public int count(String slug) {
    Integer count =
        jdbc.queryForObject(
            "select count(*) from assist_inbox where location_slug = ?", Integer.class, slug);
    return count == null ? 0 : count;
  }

  /** First claim wins. A later claim leaves the original assignee. */
  public boolean claim(String slug, String requestId, String assignee) {
    int updated =
        jdbc.update(
            """
            update assist_inbox set assignee = ?
            where request_id = ? and location_slug = ? and assignee is null and resolved = false
            """,
            assignee,
            requestId,
            slug);
    return updated == 1;
  }

  public String assignee(String slug, String requestId) {
    List<String> rows =
        jdbc.query(
            "select assignee from assist_inbox where request_id = ? and location_slug = ?",
            (rs, row) -> rs.getString("assignee"),
            requestId,
            slug);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public void acknowledge(String slug, String requestId) {
    jdbc.update(
        """
        update assist_inbox set acknowledged = true
        where request_id = ? and location_slug = ? and resolved = false
        """,
        requestId,
        slug);
  }

  public void resolve(String slug, String requestId) {
    jdbc.update(
        "update assist_inbox set resolved = true where request_id = ? and location_slug = ?",
        requestId,
        slug);
  }

  /** Escalates each overdue unresolved request once. */
  public int escalateOverdue(Instant now) {
    return jdbc.update(
        """
        update assist_inbox
        set escalated_at = ?
        where resolved = false and escalated_at is null and due_at > 0 and due_at <= ?
        """,
        now.toEpochMilli(),
        now.toEpochMilli());
  }

  public void markNotifyFailed(String slug) {
    jdbc.update(
        """
        update assist_inbox
        set notify_state = 'failed', notify_attempts = notify_attempts + 1
        where location_slug = ? and resolved = false and notify_state <> 'delivered'
        """,
        slug);
  }

  public void retryNotifications(String slug) {
    jdbc.update(
        """
        update assist_inbox
        set notify_state = 'delivered', notify_attempts = notify_attempts + 1
        where location_slug = ? and resolved = false and notify_state <> 'delivered'
        """,
        slug);
  }

  public void deliverPending(String slug) {
    jdbc.update(
        """
        update assist_inbox set notify_state = 'delivered', notify_attempts = notify_attempts + 1
        where location_slug = ? and resolved = false and notify_state = 'pending'
        """,
        slug);
  }

  public Optional<Receipt> receipt(String token) {
    if (token == null || token.isBlank()) return Optional.empty();
    List<Receipt> rows =
        jdbc.query(
            """
            select kind, acknowledged, resolved, escalated_at, due_at
            from assist_inbox where receipt_hash = ?
            """,
            (rs, row) ->
                new Receipt(
                    rs.getString("kind"),
                    rs.getBoolean("acknowledged"),
                    rs.getBoolean("resolved"),
                    rs.getObject("escalated_at") != null,
                    rs.getLong("due_at")),
            hash(token));
    return rows.stream().findFirst();
  }

  public int notifyAttempts(String requestId) {
    Integer attempts =
        jdbc.queryForObject(
            "select notify_attempts from assist_inbox where request_id = ?", Integer.class, requestId);
    return attempts == null ? 0 : attempts;
  }

  public Long escalatedAt(String requestId) {
    List<Long> rows =
        jdbc.query(
            "select escalated_at from assist_inbox where request_id = ?",
            (rs, row) -> rs.getObject("escalated_at") == null ? null : rs.getLong("escalated_at"),
            requestId);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  private static long createdAt(Map<String, Object> request, Instant fallback) {
    Object raw = request.get("createdAt");
    if (raw instanceof Number number && number.longValue() > 0) return number.longValue();
    if (raw != null) {
      try {
        long parsed = Long.parseLong(String.valueOf(raw));
        if (parsed > 0) return parsed;
      } catch (NumberFormatException ignored) {
        // Keep the inbox arrival time when the source time is missing.
      }
    }
    return fallback.toEpochMilli();
  }

  private String newReceipt() {
    byte[] bytes = new byte[16];
    random.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  static String hash(String token) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (Exception error) {
      throw new IllegalStateException("Receipt hash failed");
    }
  }

  public record Row(
      String requestId,
      String placementId,
      String kind,
      String assignee,
      boolean acknowledged,
      String notifyState,
      int notifyAttempts,
      long dueAt,
      Long escalatedAt,
      boolean resolved,
      String receiptToken) {}

  public record Receipt(String kind, boolean acknowledged, boolean resolved, boolean escalated, long dueAt) {}
}
