package qr.analytics;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ReviewStore {
  private final JdbcTemplate jdbc;

  public ReviewStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void upsert(long companyId, ReviewRow row) {
    Integer existing =
        jdbc.queryForObject(
            """
            select count(*) from reviews where company_id = ? and review_id = ?
            """,
            Integer.class,
            companyId,
            row.reviewId());
    if (existing != null && existing > 0) {
      jdbc.update(
          """
          update reviews
          set reviewer_name = ?, stars = ?, comment = ?, created_at = ?, updated_at = ?,
              reply_text = ?, reply_updated_at = ?, reply_state = ?, source = ?
          where company_id = ? and review_id = ?
          """,
          row.reviewerName(),
          row.stars(),
          row.comment(),
          row.createdAt(),
          row.updatedAt(),
          row.replyText(),
          row.replyUpdatedAt(),
          row.replyState(),
          row.source(),
          companyId,
          row.reviewId());
      return;
    }
    jdbc.update(
        """
        insert into reviews (
          company_id, review_id, reviewer_name, stars, comment, created_at, updated_at,
          reply_text, reply_updated_at, reply_state, source
        ) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        companyId,
        row.reviewId(),
        row.reviewerName(),
        row.stars(),
        row.comment(),
        row.createdAt(),
        row.updatedAt(),
        row.replyText(),
        row.replyUpdatedAt(),
        row.replyState(),
        row.source());
  }

  public void deleteFixtures(long companyId) {
    jdbc.update("delete from reviews where company_id = ? and source = 'fixture'", companyId);
  }

  public int deleteByCompany(long companyId) {
    return jdbc.update("delete from reviews where company_id = ?", companyId);
  }

  public List<ReviewRow> listAll(long companyId) {
    return list(companyId, Long.MIN_VALUE, Long.MAX_VALUE, 0, "any", "any", "", "newest");
  }

  public int count(long companyId) {
    Integer count =
        jdbc.queryForObject("select count(*) from reviews where company_id = ?", Integer.class, companyId);
    return count == null ? 0 : count;
  }

  public List<ReviewRow> list(
      long companyId,
      long fromInclusive,
      long toExclusive,
      int stars,
      String reply,
      String text,
      String query,
      String sort) {
    List<ReviewRow> rows =
        jdbc.query(
            """
            select review_id, reviewer_name, stars, comment, created_at, updated_at,
                   reply_text, reply_updated_at, reply_state, source
            from reviews
            where company_id = ? and created_at >= ? and created_at < ?
            """,
            (rs, row) -> map(rs),
            companyId,
            fromInclusive,
            toExclusive);
    String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
    String replyFilter = reply == null ? "any" : reply;
    String textFilter = text == null ? "any" : text;
    List<ReviewRow> filtered = new ArrayList<>();
    for (ReviewRow row : rows) {
      if (stars >= 1 && stars <= 5 && row.stars() != stars) continue;
      boolean hasReply = row.replyText() != null && !row.replyText().isBlank();
      if ("needs".equals(replyFilter) && hasReply) continue;
      if ("replied".equals(replyFilter) && !hasReply) continue;
      boolean hasText = row.comment() != null && !row.comment().isBlank();
      if ("text".equals(textFilter) && !hasText) continue;
      if ("stars".equals(textFilter) && hasText) continue;
      if (!q.isEmpty()) {
        String haystack = (row.reviewerName() + " " + row.comment()).toLowerCase(Locale.ROOT);
        if (!haystack.contains(q)) continue;
      }
      filtered.add(row);
    }
    Comparator<ReviewRow> comparator =
        switch (sort == null ? "newest" : sort) {
          case "oldest" -> Comparator.comparingLong(ReviewRow::createdAt);
          case "highest" -> Comparator.comparingInt(ReviewRow::stars).reversed()
              .thenComparing(Comparator.comparingLong(ReviewRow::createdAt).reversed());
          case "lowest" -> Comparator.comparingInt(ReviewRow::stars)
              .thenComparing(Comparator.comparingLong(ReviewRow::createdAt).reversed());
          default -> Comparator.comparingLong(ReviewRow::createdAt).reversed();
        };
    filtered.sort(comparator);
    return filtered;
  }

  private static ReviewRow map(ResultSet rs) throws SQLException {
    return new ReviewRow(
        rs.getString("review_id"),
        rs.getString("reviewer_name"),
        rs.getInt("stars"),
        rs.getString("comment"),
        rs.getLong("created_at"),
        rs.getLong("updated_at"),
        rs.getString("reply_text"),
        (Long) rs.getObject("reply_updated_at"),
        rs.getString("reply_state"),
        rs.getString("source"));
  }

  public record ReviewRow(
      String reviewId,
      String reviewerName,
      int stars,
      String comment,
      long createdAt,
      long updatedAt,
      String replyText,
      Long replyUpdatedAt,
      String replyState,
      String source) {}
}
