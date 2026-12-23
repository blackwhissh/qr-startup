package qr.desk;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** QR-65: one alert per review id, and private reply drafts. */
@Repository
public class ReputationStore {
  private final JdbcTemplate jdbc;

  public ReputationStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public boolean noteReview(String slug, String reviewId) {
    Integer existing =
        jdbc.queryForObject(
            "select count(*) from reputation_alerts where slug = ? and review_id = ?",
            Integer.class,
            slug,
            reviewId);
    if (existing != null && existing > 0) return false;
    jdbc.update(
        "insert into reputation_alerts (slug, review_id, created_at) values (?, ?, ?)",
        slug,
        reviewId,
        System.currentTimeMillis());
    return true;
  }

  public int alertCount(String slug) {
    Integer count =
        jdbc.queryForObject("select count(*) from reputation_alerts where slug = ?", Integer.class, slug);
    return count == null ? 0 : count;
  }

  public List<String> alerts(String slug) {
    return jdbc.query(
        "select review_id from reputation_alerts where slug = ? order by created_at",
        (rs, n) -> rs.getString(1),
        slug);
  }

  public void saveDraft(String slug, String reviewId, String body) {
    String previous = draft(slug, reviewId);
    jdbc.update("delete from review_drafts where slug = ? and review_id = ?", slug, reviewId);
    jdbc.update(
        "insert into review_drafts (slug, review_id, body, updated_at) values (?, ?, ?, ?)",
        slug,
        reviewId,
        body,
        System.currentTimeMillis());
    if (!previous.equals(body == null ? "" : body)) {
      jdbc.update(
          "update review_reply_state set approved_body = '' where slug = ? and review_id = ?",
          slug,
          reviewId);
    }
  }

  public boolean approve(String slug, String reviewId) {
    String body = draft(slug, reviewId);
    if (body.isBlank()) return false;
    String posted = postedBody(slug, reviewId);
    jdbc.update("delete from review_reply_state where slug = ? and review_id = ?", slug, reviewId);
    jdbc.update(
        "insert into review_reply_state (slug, review_id, approved_body, posted_body) values (?, ?, ?, ?)",
        slug,
        reviewId,
        body,
        body.equals(posted) ? posted : "");
    return true;
  }

  private String postedBody(String slug, String reviewId) {
    List<String> rows =
        jdbc.query(
            "select posted_body from review_reply_state where slug = ? and review_id = ?",
            (rs, n) -> rs.getString(1),
            slug,
            reviewId);
    return rows.isEmpty() || rows.get(0) == null ? "" : rows.get(0);
  }

  public String approvedBody(String slug, String reviewId) {
    List<String> rows =
        jdbc.query(
            "select approved_body from review_reply_state where slug = ? and review_id = ?",
            (rs, n) -> rs.getString(1),
            slug,
            reviewId);
    return rows.isEmpty() || rows.get(0) == null ? "" : rows.get(0);
  }

  public boolean alreadyPosted(String slug, String reviewId, String body) {
    List<String> rows =
        jdbc.query(
            "select posted_body from review_reply_state where slug = ? and review_id = ?",
            (rs, n) -> rs.getString(1),
            slug,
            reviewId);
    return !rows.isEmpty() && body.equals(rows.get(0));
  }

  public void markPosted(String slug, String reviewId, String body) {
    jdbc.update(
        "update review_reply_state set posted_body = ? where slug = ? and review_id = ?",
        body,
        slug,
        reviewId);
  }

  public String draft(String slug, String reviewId) {
    List<String> rows =
        jdbc.query(
            "select body from review_drafts where slug = ? and review_id = ?",
            (rs, n) -> rs.getString(1),
            slug,
            reviewId);
    return rows.isEmpty() ? "" : rows.get(0);
  }
}
