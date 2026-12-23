package qr.desk;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** QR-75: read-only POS sandbox receipts. A replay stores each receipt once. */
@Repository
public class PosStore {
  private static final Set<String> KINDS = Set.of("sale", "refund", "discount");

  public record Receipt(
      long id,
      String receiptId,
      String occurredAt,
      String itemId,
      String quantity,
      String amount,
      String kind,
      String discount,
      String refund,
      String status,
      String raw) {}

  public record ImportResult(int stored, int replayed, int unsupported) {}

  private final JdbcTemplate jdbc;

  public PosStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public ImportResult importSample(String slug, String sample) {
    String text = sample == null ? "" : sample.trim();
    if (text.isEmpty()) return new ImportResult(0, 0, 0);
    int stored = 0;
    int replayed = 0;
    int unsupported = 0;
    for (String rawLine : text.split("\\R")) {
      String raw = rawLine.trim();
      if (raw.isEmpty() || raw.startsWith("#")) continue;
      Parsed parsed = parse(raw);
      String key = parsed.receiptId.isEmpty() ? "raw:" + raw : parsed.receiptId;
      Integer existing =
          jdbc.queryForObject(
              "select count(*) from pos_receipts where slug = ? and receipt_key = ?",
              Integer.class,
              slug,
              key);
      if (existing != null && existing > 0) {
        replayed++;
        continue;
      }
      jdbc.update(
          """
          insert into pos_receipts
            (slug, receipt_key, receipt_id, occurred_at, item_id, quantity, amount, kind, discount, refund, status, raw)
          values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          """,
          slug,
          key,
          parsed.receiptId,
          parsed.occurredAt,
          parsed.itemId,
          parsed.quantity,
          parsed.amount,
          parsed.kind,
          parsed.discount,
          parsed.refund,
          parsed.supported ? "mapped" : "unsupported",
          raw);
      if (parsed.supported) stored++;
      else unsupported++;
    }
    return new ImportResult(stored, replayed, unsupported);
  }

  public List<Receipt> mapped(String slug) {
    return list(slug, "mapped");
  }

  public List<Receipt> unsupported(String slug) {
    return list(slug, "unsupported");
  }

  public int count(String slug) {
    Integer count =
        jdbc.queryForObject("select count(*) from pos_receipts where slug = ?", Integer.class, slug);
    return count == null ? 0 : count;
  }

  private List<Receipt> list(String slug, String status) {
    return jdbc.query(
        """
        select id, receipt_id, occurred_at, item_id, quantity, amount, kind, discount, refund, status, raw
        from pos_receipts where slug = ? and status = ? order by id
        """,
        (rs, n) ->
            new Receipt(
                rs.getLong("id"),
                rs.getString("receipt_id"),
                rs.getString("occurred_at"),
                rs.getString("item_id"),
                rs.getString("quantity"),
                rs.getString("amount"),
                rs.getString("kind"),
                rs.getString("discount"),
                rs.getString("refund"),
                rs.getString("status"),
                rs.getString("raw")),
        slug,
        status);
  }

  private static Parsed parse(String raw) {
    String[] parts = raw.split(",", -1);
    if (parts.length < 8) return Parsed.unsupported(raw);
    String receiptId = parts[0].trim();
    String occurredAt = parts[1].trim();
    String itemId = parts[2].trim();
    String quantity = parts[3].trim();
    String amount = parts[4].trim();
    String kind = parts[5].trim().toLowerCase(Locale.ROOT);
    String discount = parts[6].trim();
    String refund = parts[7].trim();
    boolean supported =
        !receiptId.isEmpty()
            && !occurredAt.isEmpty()
            && !itemId.isEmpty()
            && positive(quantity)
            && money(amount)
            && KINDS.contains(kind)
            && moneyOrZero(discount)
            && moneyOrZero(refund);
    if (!supported) {
      return new Parsed(receiptId, occurredAt, itemId, quantity, amount, kind, discount, refund, false);
    }
    return new Parsed(receiptId, occurredAt, itemId, quantity, amount, kind, discount, refund, true);
  }

  private static boolean positive(String raw) {
    BigDecimal value = number(raw);
    return value != null && value.signum() > 0;
  }

  private static boolean money(String raw) {
    return number(raw) != null;
  }

  private static boolean moneyOrZero(String raw) {
    if (raw == null || raw.isBlank()) return true;
    return number(raw) != null;
  }

  private static BigDecimal number(String raw) {
    if (raw == null) return null;
    String cleaned = raw.trim().replace(',', '.');
    if (cleaned.isEmpty()) return null;
    try {
      return new BigDecimal(cleaned);
    } catch (NumberFormatException error) {
      return null;
    }
  }

  private record Parsed(
      String receiptId,
      String occurredAt,
      String itemId,
      String quantity,
      String amount,
      String kind,
      String discount,
      String refund,
      boolean supported) {
    static Parsed unsupported(String raw) {
      return new Parsed("", "", "", "", "", "", "", "", false);
    }
  }
}
