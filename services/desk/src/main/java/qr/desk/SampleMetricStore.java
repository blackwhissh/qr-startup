package qr.desk;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Labeled demonstration measurements for manual tickets that need sample data. Rows are stored in
 * the desk database. They are not pilot evidence.
 */
@Repository
public class SampleMetricStore {
  private final JdbcTemplate jdbc;

  public record Response(
      int requests, int onTime, int missed, boolean ready, boolean inconclusive, boolean meets, String note) {}

  public record Retention(
      String venue, int handovers, int acknowledged, int renewals, int supportMinutes, boolean meets) {
    public int ackPercent() {
      if (handovers <= 0) return 0;
      return (acknowledged * 100) / handovers;
    }
  }

  public record ReviewRead(
      String listingId, String syncId, String freshness, boolean matched, boolean revokedStopped) {}

  public SampleMetricStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void loadResponse(String slug) {
    Integer existing =
        jdbc.queryForObject(
            "select count(*) from sample_response_events where slug = ? and sample = true",
            Integer.class,
            slug);
    if (existing != null && existing > 0) return;
    for (int i = 0; i < 9; i++) insertResponse(slug, "Busy", true, false);
    insertResponse(slug, "Busy", false, true);
    for (int i = 0; i < 7; i++) insertResponse(slug, "Quiet", true, false);
    for (int i = 0; i < 3; i++) insertResponse(slug, "Quiet", false, true);
  }

  public Response response(String slug) {
    Integer requests =
        jdbc.queryForObject(
            "select count(*) from sample_response_events where slug = ?", Integer.class, slug);
    Integer onTime =
        jdbc.queryForObject(
            "select count(*) from sample_response_events where slug = ? and on_time = true",
            Integer.class,
            slug);
    Integer missed =
        jdbc.queryForObject(
            "select count(*) from sample_response_events where slug = ? and missed = true",
            Integer.class,
            slug);
    int total = requests == null ? 0 : requests;
    int timely = onTime == null ? 0 : onTime;
    int missedCount = missed == null ? 0 : missed;
    if (total == 0) {
      return new Response(0, 0, 0, false, true, false, "Zero traffic is inconclusive.");
    }
    boolean meets = timely * 100 >= total * 80;
    String note =
        meets
            ? "At least 80% were acknowledged within three minutes. Missed requests stay in the denominator."
            : "Fewer than 80% were acknowledged within three minutes.";
    return new Response(total, timely, missedCount, true, false, meets, note);
  }

  public void loadRetention(String slug) {
    Integer existing =
        jdbc.queryForObject(
            "select count(*) from sample_retention where slug = ? and sample = true", Integer.class, slug);
    if (existing != null && existing > 0) return;
    insertRetention(slug, "Demonstration venue A", 20, 17, 3, 24);
    insertRetention(slug, "Demonstration venue B", 20, 14, 1, 45);
  }

  public List<Retention> retention(String slug) {
    return jdbc.query(
        """
        select venue_label, handovers, acknowledged, renewals, support_minutes
        from sample_retention where slug = ? order by venue_label
        """,
        (rs, n) -> {
          int handovers = rs.getInt("handovers");
          int acknowledged = rs.getInt("acknowledged");
          int renewals = rs.getInt("renewals");
          int minutes = rs.getInt("support_minutes");
          boolean meets =
              handovers > 0
                  && acknowledged * 100 >= handovers * 85
                  && renewals >= 3
                  && minutes < 30;
          return new Retention(
              rs.getString("venue_label"), handovers, acknowledged, renewals, minutes, meets);
        },
        slug);
  }

  public void loadReview(String slug) {
    Integer existing =
        jdbc.queryForObject(
            "select count(*) from sample_review_reads where slug = ? and sample = true",
            Integer.class,
            slug);
    if (existing != null && existing > 0) return;
    jdbc.update(
        """
        insert into sample_review_reads
          (slug, listing_id, sync_id, freshness, revoked_stopped, sample)
        values (?, 'DEMO-CAFE-1', 'DEMO-CAFE-1', 'within one hour', true, true)
        """,
        slug);
  }

  public ReviewRead review(String slug) {
    List<ReviewRead> rows =
        jdbc.query(
            """
            select listing_id, sync_id, freshness, revoked_stopped
            from sample_review_reads where slug = ?
            """,
            (rs, n) -> {
              String listing = rs.getString("listing_id");
              String sync = rs.getString("sync_id");
              return new ReviewRead(
                  listing,
                  sync,
                  rs.getString("freshness"),
                  listing.equals(sync),
                  rs.getBoolean("revoked_stopped"));
            },
            slug);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  private void insertResponse(String slug, String shift, boolean onTime, boolean missed) {
    jdbc.update(
        """
        insert into sample_response_events (slug, shift_label, on_time, missed, sample)
        values (?, ?, ?, ?, true)
        """,
        slug,
        shift,
        onTime,
        missed);
  }

  private void insertRetention(
      String slug, String venue, int handovers, int acknowledged, int renewals, int minutes) {
    jdbc.update(
        """
        insert into sample_retention
          (slug, venue_label, handovers, acknowledged, renewals, support_minutes, sample)
        values (?, ?, ?, ?, ?, ?, true)
        """,
        slug,
        venue,
        handovers,
        acknowledged,
        renewals,
        minutes);
  }
}
