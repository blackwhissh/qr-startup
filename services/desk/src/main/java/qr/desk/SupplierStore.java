package qr.desk;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** QR-73: reviewed invoice lines with unit normalization and duplicate imports. */
@Repository
public class SupplierStore {
  public record Line(
      long id,
      String item,
      String quantity,
      String unit,
      String amount,
      String source,
      String status,
      String baseUnit,
      String baseQuantity,
      String unitPrice) {}

  private final JdbcTemplate jdbc;

  public SupplierStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public boolean importSample(String slug, String sample) {
    String text = sample == null ? "" : sample.trim();
    if (text.isEmpty()) return false;
    String source = firstSource(text);
    String fingerprint = fingerprint(text);
    Integer existing =
        jdbc.queryForObject(
            "select count(*) from supplier_imports where slug = ? and fingerprint = ?",
            Integer.class,
            slug,
            fingerprint);
    if (existing != null && existing > 0) return false;
    jdbc.update(
        "insert into supplier_imports (slug, fingerprint, source, imported_at) values (?, ?, ?, ?)",
        slug,
        fingerprint,
        source,
        System.currentTimeMillis());
    Long importId =
        jdbc.queryForObject(
            "select id from supplier_imports where slug = ? and fingerprint = ?",
            Long.class,
            slug,
            fingerprint);
    for (String raw : text.split("\\R")) {
      String line = raw.trim();
      if (line.isEmpty() || line.startsWith("#")) continue;
      String[] parts = line.split(",", -1);
      if (parts.length < 5) continue;
      String item = parts[0].trim();
      String quantity = parts[1].trim();
      String unit = parts[2].trim();
      String amount = parts[3].trim();
      String link = parts[4].trim();
      if (item.isEmpty() || quantity.isEmpty() || amount.isEmpty() || link.isEmpty()) continue;
      Normalized normalized = normalize(quantity, unit, amount);
      jdbc.update(
          """
          insert into supplier_lines
            (import_id, slug, item, quantity, unit, amount, source, status, base_unit, base_quantity, unit_price)
          values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          """,
          importId,
          slug,
          item,
          quantity,
          unit,
          amount,
          link,
          normalized == null ? "pending" : "confirmed",
          normalized == null ? null : normalized.baseUnit(),
          normalized == null ? null : normalized.baseQuantity(),
          normalized == null ? null : normalized.unitPrice());
    }
    return true;
  }

  public boolean confirm(String slug, long id, String unit) {
    List<Line> rows = jdbc.query(
        "select id, item, quantity, unit, amount, source, status, base_unit, base_quantity, unit_price from supplier_lines where slug = ? and id = ? and status = 'pending'",
        (rs, n) -> map(rs),
        slug,
        id);
    if (rows.isEmpty()) return false;
    Line line = rows.getFirst();
    Normalized normalized = normalize(line.quantity(), unit, line.amount());
    if (normalized == null) return false;
    return jdbc.update(
            """
            update supplier_lines
               set unit = ?, status = 'confirmed', base_unit = ?, base_quantity = ?, unit_price = ?
             where slug = ? and id = ? and status = 'pending'
            """,
            unit.trim(),
            normalized.baseUnit(),
            normalized.baseQuantity(),
            normalized.unitPrice(),
            slug,
            id)
        > 0;
  }

  public List<Line> lines(String slug) {
    return jdbc.query(
        "select id, item, quantity, unit, amount, source, status, base_unit, base_quantity, unit_price from supplier_lines where slug = ? order by item, id",
        (rs, n) -> map(rs),
        slug);
  }

  public int lineCount(String slug) {
    Integer count =
        jdbc.queryForObject("select count(*) from supplier_lines where slug = ?", Integer.class, slug);
    return count == null ? 0 : count;
  }

  private static Line map(java.sql.ResultSet rs) throws java.sql.SQLException {
    return new Line(
        rs.getLong("id"),
        rs.getString("item"),
        rs.getString("quantity"),
        rs.getString("unit"),
        rs.getString("amount"),
        rs.getString("source"),
        rs.getString("status"),
        rs.getString("base_unit"),
        rs.getString("base_quantity"),
        rs.getString("unit_price"));
  }

  private static String firstSource(String text) {
    for (String raw : text.split("\\R")) {
      String[] parts = raw.trim().split(",", -1);
      if (parts.length >= 5 && !parts[4].trim().isEmpty()) return parts[4].trim();
    }
    return "reviewed sample";
  }

  private static String fingerprint(String text) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException error) {
      throw new IllegalStateException(error);
    }
  }

  private record Normalized(String baseUnit, String baseQuantity, String unitPrice) {}

  static Normalized normalize(String quantity, String unit, String amount) {
    BigDecimal qty = decimal(quantity);
    BigDecimal price = decimal(amount);
    if (qty == null || price == null || qty.signum() <= 0) return null;
    String chosen = unit == null ? "" : unit.trim().toLowerCase(Locale.ROOT);
    BigDecimal base;
    String baseUnit;
    switch (chosen) {
      case "kg" -> {
        base = qty;
        baseUnit = "kg";
      }
      case "g" -> {
        base = qty.divide(new BigDecimal("1000"), 6, RoundingMode.HALF_UP);
        baseUnit = "kg";
      }
      case "l" -> {
        base = qty;
        baseUnit = "l";
      }
      case "ml" -> {
        base = qty.divide(new BigDecimal("1000"), 6, RoundingMode.HALF_UP);
        baseUnit = "l";
      }
      case "each" -> {
        base = qty;
        baseUnit = "each";
      }
      default -> {
        return null;
      }
    }
    if (base.signum() <= 0) return null;
    String unitPrice = price.divide(base, 4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    return new Normalized(baseUnit, base.stripTrailingZeros().toPlainString(), unitPrice);
  }

  private static BigDecimal decimal(String raw) {
    try {
      return new BigDecimal(raw.trim().replace(',', '.'));
    } catch (RuntimeException error) {
      return null;
    }
  }

  public List<Line> confirmed(String slug) {
    List<Line> out = new ArrayList<>();
    for (Line line : lines(slug)) {
      if ("confirmed".equals(line.status())) out.add(line);
    }
    return out;
  }

  public List<Line> pending(String slug) {
    List<Line> out = new ArrayList<>();
    for (Line line : lines(slug)) {
      if ("pending".equals(line.status())) out.add(line);
    }
    return out;
  }
}
