package qr.desk;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** QR-70: equipment labels and one open incident per label. */
@Repository
public class EquipmentStore {
  public record Label(long id, String slug, String token, String name) {}

  public record Incident(long id, String slug, long labelId, String note, long dueAt, boolean resolved) {}

  private final JdbcTemplate jdbc;
  private final SecureRandom random = new SecureRandom();

  public EquipmentStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Label createLabel(String slug, String name) {
    byte[] bytes = new byte[16];
    random.nextBytes(bytes);
    String token = HexFormat.of().formatHex(bytes);
    jdbc.update(
        "insert into equipment_labels (slug, token, name, created_at) values (?, ?, ?, ?)",
        slug,
        token,
        name,
        System.currentTimeMillis());
    return findByToken(token);
  }

  public Label findByToken(String token) {
    List<Label> rows =
        jdbc.query(
            "select id, slug, token, name from equipment_labels where token = ?",
            (rs, n) -> new Label(rs.getLong("id"), rs.getString("slug"), rs.getString("token"), rs.getString("name")),
            token);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public List<Label> labels(String slug) {
    return jdbc.query(
        "select id, slug, token, name from equipment_labels where slug = ? order by id",
        (rs, n) -> new Label(rs.getLong("id"), rs.getString("slug"), rs.getString("token"), rs.getString("name")),
        slug);
  }

  /** Returns the existing open incident when the same label is reported again. */
  public Incident report(String slug, String token, String note, long dueAt) {
    Label label = findByToken(token);
    if (label == null || !slug.equals(label.slug())) return null;
    Incident open = openFor(label.id());
    if (open != null) return open;
    jdbc.update(
        """
        insert into equipment_incidents (slug, label_id, note, due_at, resolved, created_at)
        values (?, ?, ?, ?, false, ?)
        """,
        slug,
        label.id(),
        note,
        dueAt,
        System.currentTimeMillis());
    return openFor(label.id());
  }

  public boolean resolve(String slug, long incidentId) {
    return jdbc.update(
            "update equipment_incidents set resolved = true, resolved_at = ? where id = ? and slug = ? and resolved = false",
            System.currentTimeMillis(),
            incidentId,
            slug)
        > 0;
  }

  public List<Incident> history(String slug) {
    return jdbc.query(
        "select id, slug, label_id, note, due_at, resolved from equipment_incidents where slug = ? order by id",
        (rs, n) ->
            new Incident(
                rs.getLong("id"),
                rs.getString("slug"),
                rs.getLong("label_id"),
                rs.getString("note"),
                rs.getLong("due_at"),
                rs.getBoolean("resolved")),
        slug);
  }

  private Incident openFor(long labelId) {
    List<Incident> rows =
        jdbc.query(
            """
            select id, slug, label_id, note, due_at, resolved
            from equipment_incidents
            where label_id = ? and resolved = false
            order by id
            """,
            (rs, n) ->
                new Incident(
                    rs.getLong("id"),
                    rs.getString("slug"),
                    rs.getLong("label_id"),
                    rs.getString("note"),
                    rs.getLong("due_at"),
                    rs.getBoolean("resolved")),
            labelId);
    return rows.isEmpty() ? null : rows.getFirst();
  }
}
