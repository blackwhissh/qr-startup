package qr.desk;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** QR-69: one opening or closing checklist per local shift. A missed task carries over once. */
@Repository
public class ChecklistStore {
  public record Task(long id, String label, boolean done, boolean carried) {}

  public record Checklist(long id, String slug, String localDate, String shift, List<Task> tasks) {}

  private static final List<String> OPENING = List.of("Unlock the door", "Check the fridge", "Restock cups");
  private static final List<String> CLOSING = List.of("Lock the door", "Clean the tables", "Count the till");

  private final JdbcTemplate jdbc;

  public ChecklistStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public static ZoneId zone(String timezone) {
    try {
      return ZoneId.of(timezone == null || timezone.isBlank() ? "Europe/Berlin" : timezone.trim());
    } catch (RuntimeException error) {
      return ZoneId.of("Europe/Berlin");
    }
  }

  public static String shiftAt(Instant now, ZoneId zone) {
    return now.atZone(zone).toLocalTime().isBefore(LocalTime.of(15, 0)) ? "opening" : "closing";
  }

  @Transactional
  public Checklist generate(String slug, String timezone, Instant now) {
    ZoneId zone = zone(timezone);
    String localDate = LocalDate.ofInstant(now, zone).toString();
    String shift = shiftAt(now, zone);
    Long id = findId(slug, localDate, shift);
    if (id == null) {
      try {
        jdbc.update(
            "insert into shift_checklists (slug, local_date, shift, created_at) values (?, ?, ?, ?)",
            slug,
            localDate,
            shift,
            now.toEpochMilli());
      } catch (RuntimeException ignored) {
        // A retry that loses the unique insert still reads the one checklist.
      }
      id = findId(slug, localDate, shift);
    }
    if (id == null) throw new IllegalStateException("checklist");
    Integer tasks = jdbc.queryForObject("select count(*) from shift_tasks where checklist_id = ?", Integer.class, id);
    if (tasks != null && tasks == 0) {
      for (String label : "opening".equals(shift) ? OPENING : CLOSING) {
        jdbc.update(
            "insert into shift_tasks (checklist_id, label, done, carried, origin_task_id) values (?, ?, false, false, null)",
            id,
            label);
      }
      carryPrevious(slug, id);
    }
    return load(id);
  }

  public boolean complete(String slug, long taskId) {
    return jdbc.update(
            """
            update shift_tasks set done = true
            where id = ? and checklist_id in (select id from shift_checklists where slug = ?)
            """,
            taskId,
            slug)
        > 0;
  }

  private void carryPrevious(String slug, long checklistId) {
    List<Long> previous =
        jdbc.query(
            """
            select id from shift_checklists
            where slug = ? and id < ?
            order by id desc
            """,
            (rs, n) -> rs.getLong("id"),
            slug,
            checklistId);
    if (previous.isEmpty()) return;
    long from = previous.getFirst();
    List<Task> missed =
        jdbc.query(
            "select id, label, done, carried from shift_tasks where checklist_id = ? and done = false and carried = false order by id",
            (rs, n) -> new Task(rs.getLong("id"), rs.getString("label"), rs.getBoolean("done"), rs.getBoolean("carried")),
            from);
    for (Task task : missed) {
      jdbc.update(
          "insert into shift_tasks (checklist_id, label, done, carried, origin_task_id) values (?, ?, false, true, ?)",
          checklistId,
          task.label(),
          task.id());
      jdbc.update("update shift_tasks set carried = true where id = ?", task.id());
    }
  }

  private Long findId(String slug, String localDate, String shift) {
    List<Long> ids =
        jdbc.query(
            "select id from shift_checklists where slug = ? and local_date = ? and shift = ?",
            (rs, n) -> rs.getLong("id"),
            slug,
            localDate,
            shift);
    return ids.isEmpty() ? null : ids.getFirst();
  }

  private Checklist load(long id) {
    Checklist head =
        jdbc.queryForObject(
            "select id, slug, local_date, shift from shift_checklists where id = ?",
            (rs, n) -> new Checklist(rs.getLong("id"), rs.getString("slug"), rs.getString("local_date"), rs.getString("shift"), List.of()),
            id);
    List<Task> tasks =
        jdbc.query(
            "select id, label, done, carried from shift_tasks where checklist_id = ? order by id",
            (rs, n) -> new Task(rs.getLong("id"), rs.getString("label"), rs.getBoolean("done"), rs.getBoolean("carried")),
            id);
    return new Checklist(head.id(), head.slug(), head.localDate(), head.shift(), tasks);
  }
}
