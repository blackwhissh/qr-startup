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

  public boolean save(long companyId, IncomingEvent event, Instant when) {
    String requestId = event.requestId() == null || event.requestId().isBlank() ? null : event.requestId();
    if (requestId != null && seen(companyId, requestId)) return false;
    try {
      jdbc.update(
          """
          insert into events (
            occurred_at, company_id, name, actor, placement, target, device, language, placement_id,
            placement_revision, placement_label, placement_campaign, destination, placement_state, request_id)
          values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          """,
          when.toEpochMilli(),
          companyId,
          event.kind(),
          event.visitor(),
          event.entry(),
          event.target() == null ? "" : event.target(),
          event.device(),
          event.lang() == null ? "" : event.lang(),
          event.placementId() == null ? "" : event.placementId(),
          event.placementRevision() == null ? 0 : event.placementRevision(),
          event.placementLabel() == null ? "" : event.placementLabel(),
          event.placementCampaign() == null ? "" : event.placementCampaign(),
          event.destination() == null ? "" : event.destination(),
          event.placementState() == null || event.placementState().isBlank() ? "legacy" : event.placementState(),
          requestId);
      return true;
    } catch (org.springframework.dao.DuplicateKeyException duplicate) {
      return false;
    }
  }

  public boolean seen(long companyId, String requestId) {
    Integer count =
        jdbc.queryForObject(
            "select count(*) from events where company_id = ? and request_id = ?",
            Integer.class,
            companyId,
            requestId);
    return count != null && count > 0;
  }

  public List<StoredPlacement> placements(long companyId) {
    return jdbc.query(
        """
        select placement_id, placement_revision, placement_label, placement_campaign, destination, placement_state
        from events where company_id = ? order by occurred_at, id
        """,
        (rs, row) ->
            new StoredPlacement(
                rs.getString("placement_id"),
                rs.getInt("placement_revision"),
                rs.getString("placement_label"),
                rs.getString("placement_campaign"),
                rs.getString("destination"),
                rs.getString("placement_state")),
        companyId);
  }

  public List<AttributedEvent> loadAttributed(long companyId, long fromInclusive, long toExclusive) {
    return jdbc.query(
        """
        select occurred_at, name, placement, placement_id, placement_revision,
               placement_label, placement_campaign, placement_state
        from events
        where company_id = ? and occurred_at >= ? and occurred_at < ?
        order by occurred_at, id
        """,
        (rs, row) ->
            new AttributedEvent(
                rs.getLong("occurred_at"),
                rs.getString("name"),
                rs.getString("placement"),
                rs.getString("placement_id"),
                rs.getInt("placement_revision"),
                rs.getString("placement_label"),
                rs.getString("placement_campaign"),
                rs.getString("placement_state")),
        companyId,
        fromInclusive,
        toExclusive);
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
          select occurred_at, name, placement, target, device, language, placement_state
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
        select occurred_at, name, placement, target, device, language, placement_state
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
        rs.getString("language"),
        rs.getString("placement_state"));
  }

  public record IncomingEvent(
      String brand,
      String entry,
      String kind,
      String target,
      String lang,
      String device,
      String visitor,
      String placementId,
      String requestId,
      Integer placementRevision,
      String placementLabel,
      String placementCampaign,
      String destination,
      String placementState) {
    public IncomingEvent(
        String brand,
        String entry,
        String kind,
        String target,
        String lang,
        String device,
        String visitor,
        String placementId) {
      this(
          brand,
          entry,
          kind,
          target,
          lang,
          device,
          visitor,
          placementId,
          "",
          0,
          "",
          "",
          "",
          placementId == null || placementId.isBlank() ? "legacy" : "unknown");
    }
  }

  public record StoredPlacement(
      String placementId,
      int revision,
      String label,
      String campaign,
      String destination,
      String state) {}

  public record AttributedEvent(
      long at,
      String name,
      String entry,
      String placementId,
      int revision,
      String label,
      String campaign,
      String state) {}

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
      long at, String name, String placement, String target, String device, String language, String placementState) {}
}
