package qr.analytics;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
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
        insert into events (occurred_at, company_id, name, actor, placement, target, device, language, placement_id)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        when.toEpochMilli(),
        companyId,
        event.kind(),
        event.visitor(),
        event.entry(),
        event.target() == null ? "" : event.target(),
        event.device(),
        event.lang() == null ? "" : event.lang(),
        event.placementId() == null ? "" : event.placementId());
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

  public List<EventRow> loadAll(long companyId) {
    return load(companyId, Long.MIN_VALUE, Long.MAX_VALUE);
  }

  public int deleteByCompany(long companyId) {
    return jdbc.update("delete from events where company_id = ?", companyId);
  }

  public int deleteOlderThan(long cutoffExclusive) {
    return jdbc.update("delete from events where occurred_at < ?", cutoffExclusive);
  }

  public int count(long companyId) {
    Integer n = jdbc.queryForObject("select count(*) from events where company_id = ?", Integer.class, companyId);
    return n == null ? 0 : n;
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
    return recent(companyId, Long.MIN_VALUE, Long.MAX_VALUE, "all", limit);
  }

  /**
   * Newest events for one tenant inside {@code [fromInclusive, toExclusive)}. Kind is applied
   * before the row limit so an older matching event is not crowded out by newer unrelated rows.
   */
  public List<RecentEvent> recent(
      long companyId, long fromInclusive, long toExclusive, String kind, int limit) {
    boolean filterKind = kind != null && !kind.isBlank() && !"all".equalsIgnoreCase(kind);
    if (filterKind) {
      return jdbc.query(
          """
          select occurred_at, name, placement, target, device, language
          from events
          where company_id = ? and occurred_at >= ? and occurred_at < ? and name = ?
          order by occurred_at desc
          fetch first ? rows only
          """,
          (rs, rowNum) -> mapRecent(rs),
          companyId,
          fromInclusive,
          toExclusive,
          kind,
          limit);
    }
    return jdbc.query(
        """
        select occurred_at, name, placement, target, device, language
        from events
        where company_id = ? and occurred_at >= ? and occurred_at < ?
        order by occurred_at desc
        fetch first ? rows only
        """,
        (rs, rowNum) -> mapRecent(rs),
        companyId,
        fromInclusive,
        toExclusive,
        limit);
  }

  private static RecentEvent mapRecent(ResultSet rs) throws SQLException {
    return new RecentEvent(
        rs.getLong("occurred_at"),
        rs.getString("name"),
        rs.getString("placement"),
        rs.getString("target"),
        rs.getString("device"),
        rs.getString("language"));
  }

  public record IncomingEvent(
      String brand,
      String entry,
      String kind,
      String target,
      String lang,
      String device,
      String visitor,
      String placementId) {}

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
