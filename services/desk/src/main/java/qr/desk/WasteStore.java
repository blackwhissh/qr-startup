package qr.desk;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** QR-78: surplus, disposal, and recovery. Recovery cannot exceed surplus. */
@Repository
public class WasteStore {
  public record Entry(
      long id, String ingredient, String quantity, String unit, String action, String saved) {}

  private final JdbcTemplate jdbc;

  public WasteStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public boolean log(String slug, String ingredient, String quantity, String unit, String action) {
    String chosen = action == null ? "" : action.trim().toLowerCase(Locale.ROOT);
    if (!List.of("surplus", "disposal", "recovery").contains(chosen)) return false;
    BigDecimal amount = base(quantity, unit);
    if (blank(ingredient) || amount == null) return false;
    if (!"surplus".equals(chosen) && amount.compareTo(remaining(slug, ingredient, unit)) > 0) return false;
    jdbc.update(
        """
        insert into waste_entries (slug, ingredient, quantity, unit, action)
        values (?, ?, ?, ?, ?)
        """,
        slug,
        ingredient.trim(),
        quantity.trim(),
        unit.trim().toLowerCase(Locale.ROOT),
        chosen);
    return true;
  }

  public List<Entry> entries(String slug, List<SupplierStore.Line> costs) {
    return jdbc.query(
        "select id, ingredient, quantity, unit, action from waste_entries where slug = ? order by id",
        (rs, n) -> {
          String action = rs.getString("action");
          String saved = "";
          if ("recovery".equals(action)) saved = savings(rs.getString("ingredient"), rs.getString("quantity"), rs.getString("unit"), costs);
          return new Entry(
              rs.getLong("id"),
              rs.getString("ingredient"),
              rs.getString("quantity"),
              rs.getString("unit"),
              action,
              saved);
        },
        slug);
  }

  public BigDecimal remaining(String slug, String ingredient, String unit) {
    BigDecimal surplus = BigDecimal.ZERO;
    BigDecimal used = BigDecimal.ZERO;
    for (Entry entry : raw(slug)) {
      if (!entry.ingredient().equalsIgnoreCase(ingredient.trim())) continue;
      BigDecimal amount = base(entry.quantity(), entry.unit());
      if (amount == null) continue;
      if ("surplus".equals(entry.action())) surplus = surplus.add(amount);
      else used = used.add(amount);
    }
    BigDecimal left = surplus.subtract(used);
    return left.signum() < 0 ? BigDecimal.ZERO : left;
  }

  private List<Entry> raw(String slug) {
    return jdbc.query(
        "select id, ingredient, quantity, unit, action from waste_entries where slug = ? order by id",
        (rs, n) ->
            new Entry(
                rs.getLong("id"),
                rs.getString("ingredient"),
                rs.getString("quantity"),
                rs.getString("unit"),
                rs.getString("action"),
                ""),
        slug);
  }

  private static String savings(String ingredient, String quantity, String unit, List<SupplierStore.Line> costs) {
    if (costs == null) return "";
    SupplierStore.Line found = null;
    for (SupplierStore.Line line : costs) {
      if (!"confirmed".equals(line.status())) continue;
      if (!line.item().trim().equalsIgnoreCase(ingredient.trim())) continue;
      if (found == null || line.id() > found.id()) found = line;
    }
    if (found == null) return "";
    BigDecimal amount = inBase(quantity, unit, found.baseUnit());
    BigDecimal price = RecipeStore.money(found.unitPrice());
    if (amount == null || price == null) return "";
    return amount.multiply(price).setScale(2, RoundingMode.HALF_UP).toPlainString();
  }

  private static BigDecimal base(String quantity, String unit) {
    String chosen = unit == null ? "" : unit.trim().toLowerCase(Locale.ROOT);
    if ("kg".equals(chosen) || "g".equals(chosen)) return inBase(quantity, chosen, "kg");
    if ("l".equals(chosen) || "ml".equals(chosen)) return inBase(quantity, chosen, "l");
    return null;
  }

  private static BigDecimal inBase(String quantity, String unit, String baseUnit) {
    BigDecimal qty = RecipeStore.money(quantity);
    if (qty == null || qty.signum() <= 0 || baseUnit == null) return null;
    String chosen = unit == null ? "" : unit.trim().toLowerCase(Locale.ROOT);
    if (chosen.equals(baseUnit)) return qty;
    if ("g".equals(chosen) && "kg".equals(baseUnit)) {
      return qty.divide(new BigDecimal("1000"), 6, RoundingMode.HALF_UP);
    }
    if ("ml".equals(chosen) && "l".equals(baseUnit)) {
      return qty.divide(new BigDecimal("1000"), 6, RoundingMode.HALF_UP);
    }
    return null;
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }
}
