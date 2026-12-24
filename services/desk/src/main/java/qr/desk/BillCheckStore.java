package qr.desk;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * QR-90 demonstration bill check. Guest comparison stays off until the owner enables it. Sample
 * receipts are labeled. A corrected flag counts as a false positive.
 */
@Repository
public class BillCheckStore {
  public static final double MAX_FALSE_POSITIVE = 0.10;

  private final JdbcTemplate jdbc;

  public record Receipt(
      String code, String slug, String item, int chargedCents, int publishedCents, boolean corrected, boolean sample) {
    public boolean flagged() {
      return chargedCents != publishedCents;
    }
  }

  public record Dispute(long id, String code, String note, String status) {}

  public record Rate(int flagged, int falsePositives, boolean known, double rate) {}

  public BillCheckStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void loadSample(String slug) {
    Integer existing =
        jdbc.queryForObject(
            "select count(*) from bill_receipts where slug = ? and sample = true", Integer.class, slug);
    if (existing != null && existing > 0) return;
    insert(slug, "MATCH1", "Espresso", 250, 250);
    insert(slug, "MISS1", "Cake", 500, 450);
    insert(slug, "FALSE1", "Tea", 320, 300);
  }

  public void expose(String slug, boolean exposed) {
    jdbc.update("delete from bill_exposure where slug = ?", slug);
    jdbc.update("insert into bill_exposure (slug, exposed) values (?, ?)", slug, exposed);
  }

  public boolean exposed(String slug) {
    List<Boolean> rows =
        jdbc.query("select exposed from bill_exposure where slug = ?", (rs, n) -> rs.getBoolean("exposed"), slug);
    return !rows.isEmpty() && rows.getFirst();
  }

  public Receipt find(String slug, String code) {
    List<Receipt> rows =
        jdbc.query(
            """
            select code, slug, item, charged_cents, published_cents, corrected, sample
            from bill_receipts where slug = ? and code = ?
            """,
            (rs, n) ->
                new Receipt(
                    rs.getString("code"),
                    rs.getString("slug"),
                    rs.getString("item"),
                    rs.getInt("charged_cents"),
                    rs.getInt("published_cents"),
                    rs.getBoolean("corrected"),
                    rs.getBoolean("sample")),
            slug,
            code == null ? "" : code.trim().toUpperCase());
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public List<Receipt> receipts(String slug) {
    return jdbc.query(
        """
        select code, slug, item, charged_cents, published_cents, corrected, sample
        from bill_receipts where slug = ? order by code
        """,
        (rs, n) ->
            new Receipt(
                rs.getString("code"),
                rs.getString("slug"),
                rs.getString("item"),
                rs.getInt("charged_cents"),
                rs.getInt("published_cents"),
                rs.getBoolean("corrected"),
                rs.getBoolean("sample")),
        slug);
  }

  public boolean dispute(String slug, String code, String note) {
    Receipt receipt = find(slug, code);
    if (receipt == null || !exposed(slug)) return false;
    String text = note == null ? "" : note.trim();
    if (text.isEmpty() || text.length() > 200) return false;
    jdbc.update(
        "insert into bill_disputes (code, slug, note, status) values (?, ?, ?, 'open')",
        receipt.code(),
        slug,
        text);
    return true;
  }

  public List<Dispute> disputes(String slug) {
    return jdbc.query(
        "select id, code, note, status from bill_disputes where slug = ? order by id",
        (rs, n) -> new Dispute(rs.getLong("id"), rs.getString("code"), rs.getString("note"), rs.getString("status")),
        slug);
  }

  public boolean correct(String slug, String code) {
    Receipt receipt = find(slug, code);
    if (receipt == null || !receipt.flagged()) return false;
    jdbc.update("update bill_receipts set corrected = true where slug = ? and code = ?", slug, receipt.code());
    jdbc.update(
        "update bill_disputes set status = 'corrected' where slug = ? and code = ? and status = 'open'",
        slug,
        receipt.code());
    return true;
  }

  public Rate rate(String slug) {
    int flagged = 0;
    int falsePositives = 0;
    for (Receipt receipt : receipts(slug)) {
      if (!receipt.flagged()) continue;
      flagged++;
      if (receipt.corrected()) falsePositives++;
    }
    if (flagged == 0) return new Rate(0, 0, false, 0);
    return new Rate(flagged, falsePositives, true, (double) falsePositives / flagged);
  }

  private void insert(String slug, String suffix, String item, int charged, int published) {
    String code = slug.replace("-", "").toUpperCase();
    if (code.length() > 8) code = code.substring(0, 8);
    jdbc.update(
        """
        insert into bill_receipts (code, slug, item, charged_cents, published_cents, corrected, sample)
        values (?, ?, ?, ?, ?, false, true)
        """,
        code + suffix,
        slug,
        item,
        charged,
        published);
  }
}
