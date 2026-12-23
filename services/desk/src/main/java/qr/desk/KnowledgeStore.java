package qr.desk;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** QR-68: versioned location answers. Staff reads only approved rows that have not expired. */
@Repository
public class KnowledgeStore {
  public record Card(
      long id, String slug, String question, String answer, String source, String status, long expiresAt, int version) {}

  private final JdbcTemplate jdbc;

  public KnowledgeStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public long saveDraft(String slug, String question, String answer, String source, long expiresAt) {
    jdbc.update(
        """
        insert into knowledge_cards (slug, question, answer, source, status, expires_at, version, updated_at)
        values (?, ?, ?, ?, 'draft', ?, 1, ?)
        """,
        slug,
        question,
        answer,
        source,
        expiresAt,
        System.currentTimeMillis());
    Long id = jdbc.queryForObject("select max(id) from knowledge_cards where slug = ?", Long.class, slug);
    return id == null ? 0 : id;
  }

  public boolean approve(String slug, long id) {
    return jdbc.update(
            "update knowledge_cards set status = 'approved', version = version + 1, updated_at = ? where id = ? and slug = ?",
            System.currentTimeMillis(),
            id,
            slug)
        > 0;
  }

  public List<Card> visible(String slug, boolean editor, long now) {
    String sql =
        editor
            ? "select id, slug, question, answer, source, status, expires_at, version from knowledge_cards where slug = ? order by id"
            : """
              select id, slug, question, answer, source, status, expires_at, version
              from knowledge_cards
              where slug = ? and status = 'approved' and expires_at > ?
              order by id
              """;
    if (editor) {
      return jdbc.query(sql, (rs, n) -> map(rs), slug);
    }
    return jdbc.query(sql, (rs, n) -> map(rs), slug, now);
  }

  private static Card map(java.sql.ResultSet rs) throws java.sql.SQLException {
    return new Card(
        rs.getLong("id"),
        rs.getString("slug"),
        rs.getString("question"),
        rs.getString("answer"),
        rs.getString("source"),
        rs.getString("status"),
        rs.getLong("expires_at"),
        rs.getInt("version"));
  }
}
