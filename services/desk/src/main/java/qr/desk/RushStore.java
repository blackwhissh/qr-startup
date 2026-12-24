package qr.desk;

import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * QR-87 demonstration backtest. Sample covers are labeled. A weekday baseline that wins makes the
 * page abstain.
 */
@Repository
public class RushStore {
  private final JdbcTemplate jdbc;

  public record Row(int week, int weekday, int hour, int covers, boolean sample) {}

  public record Result(boolean ready, boolean abstain, double baselineError, double modelError, String note) {}

  public RushStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void loadSample(String slug) {
    Integer existing =
        jdbc.queryForObject(
            "select count(*) from rush_samples where slug = ? and sample = true", Integer.class, slug);
    if (existing != null && existing > 0) return;
    int[] hours = {12, 13, 18, 19};
    for (int week = 1; week <= 4; week++) {
      for (int weekday = 1; weekday <= 5; weekday++) {
        for (int hour : hours) {
          int covers = 8 + weekday + (hour >= 18 ? 6 : 0) + (week == 4 ? 1 : 0);
          jdbc.update(
              """
              insert into rush_samples (slug, week_no, weekday, hour_no, covers, sample)
              values (?, ?, ?, ?, ?, true)
              """,
              slug,
              week,
              weekday,
              hour,
              covers);
        }
      }
    }
  }

  public List<Row> rows(String slug) {
    return jdbc.query(
        """
        select week_no, weekday, hour_no, covers, sample from rush_samples
        where slug = ? order by week_no, weekday, hour_no
        """,
        (rs, n) ->
            new Row(
                rs.getInt("week_no"),
                rs.getInt("weekday"),
                rs.getInt("hour_no"),
                rs.getInt("covers"),
                rs.getBoolean("sample")),
        slug);
  }

  public Result evaluate(String slug) {
    List<Row> all = rows(slug);
    List<Row> train = new ArrayList<>();
    List<Row> holdout = new ArrayList<>();
    for (Row row : all) {
      if (row.week() < 4) train.add(row);
      else holdout.add(row);
    }
    if (train.isEmpty() || holdout.isEmpty()) {
      return new Result(false, true, 0, 0, "No holdout sample is loaded. The check abstains.");
    }
    double baseline = mae(holdout, train, true);
    double model = mae(holdout, train, false);
    boolean abstain = baseline <= model;
    String note =
        abstain
            ? "The weekday baseline wins or ties. No rush forecast is shown."
            : "The hour model beat the weekday baseline on this sample. The forecast stays a demonstration.";
    return new Result(true, abstain, baseline, model, note);
  }

  private static double mae(List<Row> holdout, List<Row> train, boolean weekdayBaseline) {
    double total = 0;
    for (Row row : holdout) {
      total += Math.abs(row.covers() - predict(train, row, weekdayBaseline));
    }
    return total / holdout.size();
  }

  private static double predict(List<Row> train, Row row, boolean weekdayBaseline) {
    double sum = 0;
    int count = 0;
    for (Row sample : train) {
      if (sample.hour() != row.hour()) continue;
      if (weekdayBaseline && sample.weekday() != row.weekday()) continue;
      sum += sample.covers();
      count++;
    }
    return count == 0 ? 0 : sum / count;
  }
}
