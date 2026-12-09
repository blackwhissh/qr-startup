package qr.analytics;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class EventStore {
  private final JdbcTemplate jdbc;

  public EventStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void save(long companyId, IncomingEvent event, Instant when) {
    jdbc.update(
        """
        insert into events (occurred_at, company_id, name, actor, placement, target, device, language)
        values (?, ?, ?, ?, ?, ?, ?, ?)
        """,
        when.toEpochMilli(),
        companyId,
        event.kind(),
        event.visitor(),
        event.entry(),
        event.target() == null ? "" : event.target(),
        event.device(),
        event.lang() == null ? "" : event.lang());
  }

  public List<EventRow> load(long companyId, long fromInclusive, long toExclusive) {
    return jdbc.query(
        """
        select occurred_at, name, actor, placement, target, device, language
        from events
        where company_id = ? and occurred_at >= ? and occurred_at < ?
        order by occurred_at desc
        """,
        (rs, row) -> EventRow.from(rs),
        companyId,
        fromInclusive,
        toExclusive);
  }

  public List<EventRow> loadSince(long companyId, long fromInclusive) {
    return jdbc.query(
        """
        select occurred_at, name, actor, placement, target, device, language
        from events
        where company_id = ? and occurred_at >= ?
        order by occurred_at desc
        """,
        (rs, row) -> EventRow.from(rs),
        companyId,
        fromInclusive);
  }

  public List<RecentEvent> recent(long companyId, int limit) {
    List<RecentEvent> rows = new ArrayList<>();
    jdbc.query(
        """
        select occurred_at, name, placement, target, device, language
        from events
        where company_id = ?
        order by occurred_at desc
        fetch first ? rows only
        """,
        rs -> {
          rows.add(
              new RecentEvent(
                  rs.getLong("occurred_at"),
                  rs.getString("name"),
                  rs.getString("placement"),
                  rs.getString("target"),
                  rs.getString("device"),
                  rs.getString("language")));
        },
        companyId,
        limit);
    return rows;
  }

  public record IncomingEvent(
      String brand,
      String entry,
      String kind,
      String target,
      String lang,
      String device,
      String visitor) {}

  public record EventRow(
      Instant at,
      String name,
      String actor,
      String placement,
      String target,
      String device,
      String language) {
    static EventRow from(ResultSet rs) throws SQLException {
      return new EventRow(
          Instant.ofEpochMilli(rs.getLong("occurred_at")),
          rs.getString("name"),
          rs.getString("actor"),
          rs.getString("placement"),
          rs.getString("target"),
          rs.getString("device"),
          rs.getString("language"));
    }
  }

  public record RecentEvent(
      long at, String name, String placement, String target, String device, String language) {}
}
