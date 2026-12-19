package qr.desk;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class CommercialMetrics {
  private final JdbcTemplate jdbc;

  public CommercialMetrics(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Report report(Long acquisitionCostMinor) {
    List<Row> rows =
        jdbc.query(
            """
            select o.slug, i.currency, i.total, i.billing_interval, i.kind, i.status
            from invoices i
            join organizations o on o.id = i.organization_id
            order by i.issued_at
            """,
            (rs, row) ->
                new Row(
                    rs.getString("slug"),
                    rs.getString("currency"),
                    rs.getLong("total"),
                    rs.getString("billing_interval"),
                    rs.getString("kind"),
                    rs.getString("status")));
    Map<String, Long> revenue = new LinkedHashMap<>();
    Map<String, Row> latest = new LinkedHashMap<>();
    int renewals = 0;
    int paying = 0;
    java.util.Set<String> payingSlugs = new java.util.LinkedHashSet<>();
    for (Row row : rows) {
      if (demo(row.slug()) || !"paid".equals(row.status())) continue;
      revenue.merge(row.currency(), row.total(), Long::sum);
      latest.put(row.slug(), row);
      if ("renewal.succeeded".equals(row.kind())) renewals++;
      payingSlugs.add(row.slug());
    }
    Map<String, Long> mrr = new LinkedHashMap<>();
    for (Row row : latest.values()) {
      long monthly = "annual".equals(row.interval()) ? row.total() / 12 : row.total();
      mrr.merge(row.currency(), monthly, Long::sum);
    }
    paying = payingSlugs.size();
    Map<String, Long> arr = new LinkedHashMap<>();
    mrr.forEach((currency, value) -> arr.put(currency, value * 12));
    String cost = acquisitionCostMinor == null ? "unknown" : String.valueOf(acquisitionCostMinor);
    return new Report(paying, renewals, revenue, mrr, arr, cost);
  }

  static boolean demo(String slug) {
    return slug == null || "cafe".equals(slug) || slug.startsWith("demo");
  }

  private record Row(String slug, String currency, long total, String interval, String kind, String status) {}

  public record Report(
      int payingAccounts,
      int renewals,
      Map<String, Long> revenueByCurrency,
      Map<String, Long> mrrByCurrency,
      Map<String, Long> arrByCurrency,
      String acquisitionCost) {}
}
