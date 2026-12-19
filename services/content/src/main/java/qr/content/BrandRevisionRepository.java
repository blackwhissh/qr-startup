package qr.content;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class BrandRevisionRepository {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final JdbcTemplate jdbc;

  public BrandRevisionRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void record(String slug, long revision, String documentJson, String editor) {
    String who = editor == null || editor.isBlank() ? "system" : editor.trim();
    if (who.length() > 200) who = who.substring(0, 200);
    Instant now = Instant.now();
    Integer existing =
        jdbc.queryForObject(
            "select count(*) from brand_revisions where slug = ? and revision = ?",
            Integer.class,
            slug,
            revision);
    if (existing != null && existing > 0) return;
    jdbc.update(
        """
        insert into brand_revisions (slug, revision, document_json, editor, created_at)
        values (?, ?, ?, ?, ?)
        """,
        slug,
        revision,
        documentJson,
        who,
        Timestamp.from(now));
    for (PriceRow row : prices(documentJson)) {
      jdbc.update(
          """
          insert into brand_price_ledger
            (slug, revision, group_id, item_id, item_name, price, editor, recorded_at)
          values (?, ?, ?, ?, ?, ?, ?, ?)
          """,
          slug,
          revision,
          row.groupId(),
          row.itemId(),
          row.itemName(),
          row.price(),
          who,
          Timestamp.from(now));
    }
  }

  public Optional<String> document(String slug, long revision) {
    return jdbc
        .query(
            "select document_json from brand_revisions where slug = ? and revision = ?",
            (rs, i) -> rs.getString(1),
            slug,
            revision)
        .stream()
        .findFirst();
  }

  public List<RevisionSummary> list(String slug) {
    return jdbc.query(
        """
        select revision, editor, created_at
        from brand_revisions where slug = ?
        order by revision desc
        """,
        (rs, i) ->
            new RevisionSummary(
                rs.getLong("revision"),
                rs.getString("editor"),
                rs.getTimestamp("created_at").toInstant().toString()),
        slug);
  }

  public List<PriceRow> pricesAt(String slug, long revision) {
    return jdbc.query(
        """
        select group_id, item_id, item_name, price, editor, recorded_at
        from brand_price_ledger where slug = ? and revision = ?
        order by item_id
        """,
        (rs, i) ->
            new PriceRow(
                rs.getString("group_id"),
                rs.getString("item_id"),
                rs.getString("item_name"),
                rs.getString("price"),
                rs.getString("editor"),
                rs.getTimestamp("recorded_at").toInstant().toString()),
        slug,
        revision);
  }

  @SuppressWarnings("unchecked")
  static List<PriceRow> prices(String documentJson) {
    Map<String, Object> brand = JSON.readValue(documentJson, Map.class);
    Object raw = brand.get("menuGroups");
    List<PriceRow> rows = new ArrayList<>();
    if (!(raw instanceof List<?> groups)) return rows;
    for (Object groupRow : groups) {
      if (!(groupRow instanceof Map<?, ?> group)) continue;
      String groupId = text(group.get("id"));
      Object itemsRaw = group.get("items");
      if (!(itemsRaw instanceof List<?> items)) continue;
      for (Object itemRow : items) {
        if (!(itemRow instanceof Map<?, ?> item)) continue;
        String itemId = text(item.get("id"));
        if (itemId.isBlank()) continue;
        String name = text(item.get("name"));
        if (name.length() > 80) name = name.substring(0, 80);
        String price = text(item.get("price"));
        if (price.length() > 24) price = price.substring(0, 24);
        rows.add(new PriceRow(groupId, itemId, name, price, "", ""));
      }
    }
    return rows;
  }

  private static String text(Object value) {
    return value instanceof String s ? s : "";
  }

  public record RevisionSummary(long revision, String editor, String createdAt) {}

  public record PriceRow(
      String groupId, String itemId, String itemName, String price, String editor, String recordedAt) {}
}
