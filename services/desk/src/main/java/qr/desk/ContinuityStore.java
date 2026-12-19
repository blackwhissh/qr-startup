package qr.desk;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** QR-71: approved incident procedures, role limits, and acknowledgement. */
@Repository
public class ContinuityStore {
  public record Procedure(
      long id, String slug, String title, String body, String fallback, String audience, String status, int version) {}

  private final JdbcTemplate jdbc;

  public ContinuityStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void saveDraft(String slug, String title, String body, String fallback, String audience) {
    jdbc.update(
        """
        insert into continuity_procedures (slug, title, body, fallback, audience, status, version, updated_at)
        values (?, ?, ?, ?, ?, 'draft', 1, ?)
        """,
        slug,
        title,
        body,
        fallback,
        audience,
        System.currentTimeMillis());
  }

  public boolean approve(String slug, long id) {
    return jdbc.update(
            """
            update continuity_procedures
            set status = 'approved', version = version + 1, updated_at = ?
            where id = ? and slug = ? and status = 'draft'
            """,
            System.currentTimeMillis(),
            id,
            slug)
        > 0;
  }

  public List<Procedure> visible(String slug, boolean editor, String role) {
    List<Procedure> rows =
        jdbc.query(
            """
            select id, slug, title, body, fallback, audience, status, version
            from continuity_procedures where slug = ? order by id
            """,
            (rs, n) ->
                new Procedure(
                    rs.getLong("id"),
                    rs.getString("slug"),
                    rs.getString("title"),
                    rs.getString("body"),
                    rs.getString("fallback"),
                    rs.getString("audience"),
                    rs.getString("status"),
                    rs.getInt("version")),
            slug);
    return rows.stream()
        .filter(row -> editor || "approved".equals(row.status()))
        .filter(row -> editor || allowed(role, row.audience()))
        .toList();
  }

  public boolean acknowledge(String slug, long procedureId, long accountId) {
    Integer approved =
        jdbc.queryForObject(
            "select count(*) from continuity_procedures where id = ? and slug = ? and status = 'approved'",
            Integer.class,
            procedureId,
            slug);
    if (approved == null || approved == 0) return false;
    Integer existing =
        jdbc.queryForObject(
            "select count(*) from continuity_acks where procedure_id = ? and account_id = ?",
            Integer.class,
            procedureId,
            accountId);
    if (existing != null && existing > 0) return true;
    jdbc.update(
        "insert into continuity_acks (procedure_id, account_id, slug, acknowledged_at) values (?, ?, ?, ?)",
        procedureId,
        accountId,
        slug,
        System.currentTimeMillis());
    return true;
  }

  public boolean acknowledged(long procedureId, long accountId) {
    Integer count =
        jdbc.queryForObject(
            "select count(*) from continuity_acks where procedure_id = ? and account_id = ?",
            Integer.class,
            procedureId,
            accountId);
    return count != null && count > 0;
  }

  static boolean allowed(String role, String audience) {
    int have = rank(role);
    int need = rank(audience);
    return have >= need && need > 0;
  }

  private static int rank(String role) {
    if (role == null) return 0;
    return switch (role) {
      case "staff" -> 1;
      case "manager" -> 2;
      case "admin", "owner", "operator" -> 3;
      default -> 0;
    };
  }
}
