package qr.analytics;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
public class DemoObservationController {
  private static final Set<String> NAVIGATION = Set.of("enter", "next", "back", "revisit", "replay");
  private static final Map<String,Integer> ACTION_STEPS = Map.of(
      "table-scan", 3, "menu-open", 3, "bill-scan", 5, "open-review", 6,
      "submit-review", 7, "owner-signin", 8, "overview", 8, "placements", 8, "reviews", 8);
  private final JdbcTemplate db;

  public DemoObservationController(JdbcTemplate db) { this.db = db; }

  public record Event(UUID run, int seq, int step, String action, String lang) {}

  @PostMapping("/api/demo/events")
  public ResponseEntity<Void> observe(@RequestBody Event e) {
    if (e == null || e.run() == null || e.seq() < 1 || e.seq() > 10000 || e.step() < 1 || e.step() > 8
        || e.action() == null || (!"en".equals(e.lang()) && !"de".equals(e.lang()))
        || !(NAVIGATION.contains(e.action()) || ACTION_STEPS.getOrDefault(e.action(), 0) == e.step())) {
      return ResponseEntity.badRequest().build();
    }
    try {
      db.update("insert into demo_events (run_id, sequence_no, observed_at, step_no, action, language) values (?,?,?,?,?,?)",
          e.run(), e.seq(), System.currentTimeMillis(), e.step(), e.action(), e.lang());
    } catch (DuplicateKeyException ignored) {
      // A retry of the same browser event has already been recorded.
    }
    return ResponseEntity.noContent().build();
  }

  public record StepCount(int step, long visits) {}
  public record LogRow(long at, String run, int seq, int step, String action, String lang) {}
  public record Report(long visits, List<StepCount> reach, List<StepCount> inactive, List<LogRow> log) {}

  @GetMapping("/internal/demo/report")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Report report() {
    long now = System.currentTimeMillis();
    long since = now - Duration.ofDays(7).toMillis();
    long idle = now - Duration.ofMinutes(30).toMillis();
    long visits = db.queryForObject("select count(distinct run_id) from demo_events where observed_at >= ?", Long.class, since);
    var reach = db.query("""
        select step_no, count(distinct run_id) from demo_events where observed_at >= ?
        group by step_no order by step_no
        """, (rs, i) -> new StepCount(rs.getInt(1), rs.getLong(2)), since);
    var inactive = db.query("""
        select furthest, count(*) from (
          select max(step_no) as furthest from demo_events where observed_at >= ?
          group by run_id having max(step_no) < 8 and max(observed_at) < ?
        ) runs group by furthest order by furthest
        """, (rs, i) -> new StepCount(rs.getInt(1), rs.getLong(2)), since, idle);
    var log = db.query("""
        select observed_at, run_id, sequence_no, step_no, action, language from demo_events
        where observed_at >= ? order by observed_at desc, run_id, sequence_no desc limit 150
        """, (rs, i) -> new LogRow(rs.getLong(1), rs.getString(2), rs.getInt(3), rs.getInt(4),
            rs.getString(5), rs.getString(6)), since);
    return new Report(visits, reach, inactive, log);
  }
}
