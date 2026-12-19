package qr.content;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BrandDocumentRepository {
  private final JdbcTemplate jdbc;

  public BrandDocumentRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Optional<BrandDocument> findBySlug(String slug) {
    return jdbc
        .query(
            """
            select company_id, slug, document_json, revision, live_revision, updated_at
            from brand_documents where slug = ?
            """,
            (rs, row) -> map(rs),
            slug)
        .stream()
        .findFirst();
  }

  public void insert(long companyId, String slug, String documentJson, long revision, long liveRevision) {
    jdbc.update(
        """
        insert into brand_documents (company_id, slug, document_json, revision, live_revision, updated_at)
        values (?, ?, ?, ?, ?, ?)
        """,
        companyId,
        slug,
        documentJson,
        revision,
        liveRevision,
        Timestamp.from(Instant.now()));
  }

  /**
   * Optimistic update. Returns true when the row matched {@code expectedRevision} and was updated.
   */
  public boolean updateDocument(String slug, String documentJson, long expectedRevision, long nextRevision) {
    int updated =
        jdbc.update(
            """
            update brand_documents
            set document_json = ?, revision = ?, updated_at = ?
            where slug = ? and revision = ?
            """,
            documentJson,
            nextRevision,
            Timestamp.from(Instant.now()),
            slug,
            expectedRevision);
    return updated == 1;
  }

  public boolean replaceJsonKeepRevision(String slug, String documentJson, long revision) {
    int updated =
        jdbc.update(
            """
            update brand_documents
            set document_json = ?, updated_at = ?
            where slug = ? and revision = ?
            """,
            documentJson,
            Timestamp.from(Instant.now()),
            slug,
            revision);
    return updated == 1;
  }

  public void markLive(String slug, long liveRevision) {
    jdbc.update(
        "update brand_documents set live_revision = ?, updated_at = ? where slug = ?",
        liveRevision,
        Timestamp.from(Instant.now()),
        slug);
  }

  public void deleteBySlug(String slug) {
    jdbc.update("delete from brand_documents where slug = ?", slug);
  }

  private static BrandDocument map(ResultSet rs) throws SQLException {
    Timestamp updated = rs.getTimestamp("updated_at");
    return new BrandDocument(
        rs.getLong("company_id"),
        rs.getString("slug"),
        rs.getString("document_json"),
        rs.getLong("revision"),
        rs.getLong("live_revision"),
        updated == null ? Instant.EPOCH : updated.toInstant());
  }
}
