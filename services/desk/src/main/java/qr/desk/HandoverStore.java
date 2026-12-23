package qr.desk;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class HandoverStore {
  static final Set<String> CATEGORIES = Set.of("service", "stock", "equipment", "other");
  private final JdbcTemplate jdbc;

  public HandoverStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void add(
      String slug,
      String category,
      String responsibility,
      String body,
      String requestId,
      String author,
      Instant now) {
    jdbc.update(
        """
        insert into handover_notes
          (location_slug, category, responsibility, body, request_id, author_email, created_at)
        values (?, ?, ?, ?, ?, ?, ?)
        """,
        slug,
        category,
        responsibility,
        body,
        requestId == null || requestId.isBlank() ? null : requestId,
        author,
        now.toEpochMilli());
    String detail = category + " · " + responsibility;
    jdbc.update(
        """
        insert into audit_events (at, actor_email, action, location_slug, detail)
        values (?, ?, 'handover-note', ?, ?)
        """,
        now.toEpochMilli(),
        author,
        slug,
        detail.length() > 240 ? detail.substring(0, 240) : detail);
  }

  public List<Note> list(String slug) {
    return jdbc.query(
        """
        select id, category, responsibility, body, request_id, author_email, created_at,
               acknowledged_at, acknowledged_by, resolved
        from handover_notes where location_slug = ? order by created_at desc, id desc
        """,
        (rs, row) ->
            new Note(
                rs.getLong("id"),
                rs.getString("category"),
                rs.getString("responsibility"),
                rs.getString("body"),
                rs.getString("request_id"),
                rs.getString("author_email"),
                rs.getLong("created_at"),
                rs.getObject("acknowledged_at") == null ? null : rs.getLong("acknowledged_at"),
                rs.getString("acknowledged_by"),
                rs.getBoolean("resolved")),
        slug);
  }

  public List<Note> open(String slug) {
    return list(slug).stream().filter(note -> !note.resolved()).toList();
  }

  /** First acknowledgement wins. A later tap leaves the original acknowledgement. */
  public boolean acknowledge(String slug, long id, String actor, Instant now) {
    int updated =
        jdbc.update(
            """
            update handover_notes
            set acknowledged_at = ?, acknowledged_by = ?
            where id = ? and location_slug = ? and resolved = false and acknowledged_at is null
            """,
            now.toEpochMilli(),
            actor,
            id,
            slug);
    return updated == 1;
  }

  public void resolve(String slug, long id) {
    jdbc.update(
        "update handover_notes set resolved = true where id = ? and location_slug = ?", id, slug);
  }

  public Long acknowledgedAt(String slug, long id) {
    List<Long> rows =
        jdbc.query(
            "select acknowledged_at from handover_notes where id = ? and location_slug = ?",
            (rs, row) -> rs.getObject("acknowledged_at") == null ? null : rs.getLong("acknowledged_at"),
            id,
            slug);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public int auditCount(String slug) {
    Integer count =
        jdbc.queryForObject(
            "select count(*) from audit_events where location_slug = ? and action = 'handover-note'",
            Integer.class,
            slug);
    return count == null ? 0 : count;
  }

  public record Note(
      long id,
      String category,
      String responsibility,
      String body,
      String requestId,
      String authorEmail,
      long createdAt,
      Long acknowledgedAt,
      String acknowledgedBy,
      boolean resolved) {}
}
