package qr.content;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BrandDraftRepository {
  private final JdbcTemplate jdbc;

  public BrandDraftRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Optional<Draft> findBySlug(String slug) {
    return jdbc
        .query(
            "select slug, document_json, revision, editor, updated_at from brand_drafts where slug = ?",
            (rs, i) ->
                new Draft(
                    rs.getString("slug"),
                    rs.getString("document_json"),
                    rs.getLong("revision"),
                    rs.getString("editor"),
                    rs.getTimestamp("updated_at").toInstant()),
            slug)
        .stream()
        .findFirst();
  }

  public void upsert(String slug, String documentJson, long revision, String editor) {
    String who = editor == null || editor.isBlank() ? "system" : editor.trim();
    if (who.length() > 200) who = who.substring(0, 200);
    int updated =
        jdbc.update(
            """
            update brand_drafts
            set document_json = ?, revision = ?, editor = ?, updated_at = ?
            where slug = ?
            """,
            documentJson,
            revision,
            who,
            Timestamp.from(Instant.now()),
            slug);
    if (updated == 0) {
      jdbc.update(
          """
          insert into brand_drafts (slug, document_json, revision, editor, updated_at)
          values (?, ?, ?, ?, ?)
          """,
          slug,
          documentJson,
          revision,
          who,
          Timestamp.from(Instant.now()));
    }
  }

  public void deleteBySlug(String slug) {
    jdbc.update("delete from brand_drafts where slug = ?", slug);
  }

  public record Draft(String slug, String documentJson, long revision, String editor, Instant updatedAt) {}
}
