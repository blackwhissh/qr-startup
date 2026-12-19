package qr.desk;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class InboxStore {
  private final JdbcTemplate jdbc;

  public InboxStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void sync(String slug, List<Map<String, Object>> requests) {
    if (requests == null) return;
    for (Map<String, Object> request : requests) {
      String id = String.valueOf(request.getOrDefault("id", ""));
      if (id.isBlank() || "null".equals(id)) continue;
      Integer existing =
          jdbc.queryForObject(
              "select count(*) from assist_inbox where request_id = ?", Integer.class, id);
      if (existing != null && existing > 0) continue;
      jdbc.update(
          """
          insert into assist_inbox
            (request_id, location_slug, placement_id, kind, assignee, acknowledged, notify_state, notify_attempts, created_at)
          values (?, ?, ?, ?, null, false, 'pending', 0, ?)
          """,
          id,
          slug,
          String.valueOf(request.getOrDefault("placementId", "")),
          String.valueOf(request.getOrDefault("kind", "")),
          Instant.now().toEpochMilli());
    }
  }

  public List<Row> list(String slug) {
    return jdbc.query(
        """
        select request_id, placement_id, kind, assignee, acknowledged, notify_state, notify_attempts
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
                rs.getInt("notify_attempts")),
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
            where request_id = ? and location_slug = ? and assignee is null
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
        "update assist_inbox set acknowledged = true where request_id = ? and location_slug = ?",
        requestId,
        slug);
  }

  public void markNotifyFailed(String slug) {
    jdbc.update(
        """
        update assist_inbox
        set notify_state = 'failed', notify_attempts = notify_attempts + 1
        where location_slug = ? and notify_state <> 'delivered'
        """,
        slug);
  }

  public void retryNotifications(String slug) {
    jdbc.update(
        """
        update assist_inbox
        set notify_state = 'delivered', notify_attempts = notify_attempts + 1
        where location_slug = ? and notify_state <> 'delivered'
        """,
        slug);
  }

  public void deliverPending(String slug) {
    jdbc.update(
        """
        update assist_inbox set notify_state = 'delivered', notify_attempts = notify_attempts + 1
        where location_slug = ? and notify_state = 'pending'
        """,
        slug);
  }

  public record Row(
      String requestId,
      String placementId,
      String kind,
      String assignee,
      boolean acknowledged,
      String notifyState,
      int notifyAttempts) {}
}
