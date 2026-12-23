package qr.analytics;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AssistStore {
  private final JdbcTemplate jdbc;
  private final SecureRandom random = new SecureRandom();

  public AssistStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Saved accept(long companyId, String slug, String placementId, String kind, String requestId) {
    List<Saved> sameRequest =
        jdbc.query(
            """
            select id, kind, status from assist_requests
            where company_id = ? and request_id = ?
            """,
            (rs, row) -> new Saved(rs.getString("id"), rs.getString("kind"), rs.getString("status"), true),
            companyId,
            requestId);
    if (!sameRequest.isEmpty()) return sameRequest.getFirst();

    List<Saved> open =
        jdbc.query(
            """
            select id, kind, status from assist_requests
            where company_id = ? and placement_id = ? and kind = ? and status = 'open'
            order by created_at, id
            """,
            (rs, row) -> new Saved(rs.getString("id"), rs.getString("kind"), rs.getString("status"), true),
            companyId,
            placementId,
            kind);
    if (!open.isEmpty()) return open.getFirst();

    String id = nextId();
    jdbc.update(
        """
        insert into assist_requests
          (id, company_id, company_slug, placement_id, kind, status, request_id, created_at)
        values (?, ?, ?, ?, ?, 'open', ?, ?)
        """,
        id,
        companyId,
        slug,
        placementId,
        kind,
        requestId,
        Instant.now().toEpochMilli());
    return new Saved(id, kind, "open", false);
  }

  public List<Row> openFor(String slug) {
    return jdbc.query(
        """
        select id, placement_id, kind, status, created_at
        from assist_requests
        where company_slug = ? and status = 'open'
        order by created_at, id
        """,
        (rs, row) ->
            new Row(
                rs.getString("id"),
                rs.getString("placement_id"),
                rs.getString("kind"),
                rs.getString("status"),
                rs.getLong("created_at")),
        slug);
  }

  public int countOpen(String slug, String placementId, String kind) {
    Integer count =
        jdbc.queryForObject(
            """
            select count(*) from assist_requests
            where company_slug = ? and placement_id = ? and kind = ? and status = 'open'
            """,
            Integer.class,
            slug,
            placementId,
            kind);
    return count == null ? 0 : count;
  }

  private String nextId() {
    byte[] bytes = new byte[8];
    random.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  public record Saved(String id, String kind, String status, boolean duplicate) {}

  public record Row(String id, String placementId, String kind, String status, long createdAt) {}
}
