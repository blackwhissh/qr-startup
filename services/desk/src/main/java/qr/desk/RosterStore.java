package qr.desk;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * QR-86 demonstration roster. Sample shifts are labeled. Payroll and HR stay outside this page.
 */
@Repository
public class RosterStore {
  private final JdbcTemplate jdbc;

  public record Shift(long id, String staff, String day, int startHour, int endHour, boolean sample) {}

  public record Swap(long id, long shiftId, String replacement, String status) {}

  public RosterStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void loadSample(String slug) {
    Integer existing =
        jdbc.queryForObject(
            "select count(*) from roster_shifts where slug = ? and sample = true", Integer.class, slug);
    if (existing != null && existing > 0) return;
    insert(slug, "Mira", "Monday", 8, 14, true);
    insert(slug, "Jonas", "Monday", 14, 22, true);
    insert(slug, "Mira", "Tuesday", 8, 14, true);
    insert(slug, "Levan", "Tuesday", 14, 22, true);
  }

  public List<Shift> shifts(String slug) {
    return jdbc.query(
        """
        select id, staff_label, day_label, start_hour, end_hour, sample
        from roster_shifts where slug = ? order by id
        """,
        (rs, n) ->
            new Shift(
                rs.getLong("id"),
                rs.getString("staff_label"),
                rs.getString("day_label"),
                rs.getInt("start_hour"),
                rs.getInt("end_hour"),
                rs.getBoolean("sample")),
        slug);
  }

  public List<Swap> swaps(String slug) {
    return jdbc.query(
        "select id, shift_id, replacement, status from roster_swaps where slug = ? order by id",
        (rs, n) ->
            new Swap(
                rs.getLong("id"),
                rs.getLong("shift_id"),
                rs.getString("replacement"),
                rs.getString("status")),
        slug);
  }

  public boolean requestSwap(String slug, long shiftId, String replacement) {
    String name = replacement == null ? "" : replacement.trim();
    if (name.isEmpty() || name.length() > 40) return false;
    Integer owned =
        jdbc.queryForObject(
            "select count(*) from roster_shifts where id = ? and slug = ?", Integer.class, shiftId, slug);
    if (owned == null || owned == 0) return false;
    jdbc.update(
        "insert into roster_swaps (slug, shift_id, replacement, status) values (?, ?, ?, 'open')",
        slug,
        shiftId,
        name);
    return true;
  }

  public boolean approve(String slug, long swapId) {
    List<Swap> found =
        jdbc.query(
            "select id, shift_id, replacement, status from roster_swaps where id = ? and slug = ?",
            (rs, n) ->
                new Swap(
                    rs.getLong("id"),
                    rs.getLong("shift_id"),
                    rs.getString("replacement"),
                    rs.getString("status")),
            swapId,
            slug);
    if (found.isEmpty() || !"open".equals(found.getFirst().status())) return false;
    Swap swap = found.getFirst();
    jdbc.update(
        "update roster_shifts set staff_label = ? where id = ? and slug = ?",
        swap.replacement(),
        swap.shiftId(),
        slug);
    jdbc.update("update roster_swaps set status = 'approved' where id = ? and slug = ?", swapId, slug);
    return true;
  }

  private void insert(String slug, String staff, String day, int start, int end, boolean sample) {
    jdbc.update(
        """
        insert into roster_shifts (slug, staff_label, day_label, start_hour, end_hour, sample)
        values (?, ?, ?, ?, ?, ?)
        """,
        slug,
        staff,
        day,
        start,
        end,
        sample);
  }
}
