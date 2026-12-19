package qr.desk;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** QR-74: approved recipes and dated margin estimates. */
@Repository
public class RecipeStore {
  public record Line(
      long id,
      String dishId,
      String dishName,
      String ingredient,
      String quantity,
      String unit,
      String status,
      String approvedOn) {}

  public record Estimate(String dishId, String dishName, String menuPrice, String margin, String label, boolean known) {}

  private final JdbcTemplate jdbc;

  public RecipeStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void add(String slug, String dishId, String dishName, String ingredient, String quantity, String unit) {
    if (blank(dishId) || blank(dishName) || blank(ingredient) || blank(quantity) || blank(unit)) return;
    jdbc.update(
        """
        insert into recipe_lines (slug, dish_id, dish_name, ingredient, quantity, unit, status)
        values (?, ?, ?, ?, ?, ?, 'draft')
        """,
        slug,
        dishId.trim(),
        dishName.trim(),
        ingredient.trim(),
        quantity.trim(),
        unit.trim());
  }

  public void approve(String slug, String dishId) {
    jdbc.update(
        "update recipe_lines set status = 'approved', approved_on = ? where slug = ? and dish_id = ? and status = 'draft'",
        LocalDate.now(ZoneOffset.UTC).toString(),
        slug,
        dishId);
  }

  public List<Line> lines(String slug) {
    return jdbc.query(
        "select id, dish_id, dish_name, ingredient, quantity, unit, status, approved_on from recipe_lines where slug = ? order by dish_id, id",
        (rs, n) ->
            new Line(
                rs.getLong("id"),
                rs.getString("dish_id"),
                rs.getString("dish_name"),
                rs.getString("ingredient"),
                rs.getString("quantity"),
                rs.getString("unit"),
                rs.getString("status"),
                rs.getString("approved_on")),
        slug);
  }

  public List<Estimate> estimates(String slug, Map<String, String> menuPrices, List<SupplierStore.Line> costs) {
    Map<String, List<Line>> approved = new LinkedHashMap<>();
    for (Line line : lines(slug)) {
      if (!"approved".equals(line.status())) continue;
      approved.computeIfAbsent(line.dishId(), key -> new ArrayList<>()).add(line);
    }
    List<Estimate> out = new ArrayList<>();
    for (List<Line> recipe : approved.values()) {
      Line first = recipe.getFirst();
      String priceText = menuPrices.getOrDefault(first.dishId(), "");
      BigDecimal menu = money(priceText);
      BigDecimal cost = BigDecimal.ZERO;
      boolean known = menu != null;
      String dated = first.approvedOn() == null ? "" : first.approvedOn();
      for (Line line : recipe) {
        if (line.approvedOn() != null) dated = line.approvedOn();
        SupplierStore.Line supply = latest(costs, line.ingredient());
        BigDecimal baseQty = supply == null ? null : inBase(line.quantity(), line.unit(), supply.baseUnit());
        BigDecimal unitPrice = supply == null ? null : money(supply.unitPrice());
        if (baseQty == null || unitPrice == null) {
          known = false;
          break;
        }
        cost = cost.add(baseQty.multiply(unitPrice));
      }
      if (!known) {
        out.add(new Estimate(first.dishId(), first.dishName(), priceText, "", "Cost unknown", false));
        continue;
      }
      BigDecimal margin = menu.subtract(cost).setScale(2, RoundingMode.HALF_UP);
      out.add(
          new Estimate(
              first.dishId(),
              first.dishName(),
              priceText,
              margin.toPlainString(),
              "Estimate · " + dated,
              true));
    }
    return out;
  }

  private static SupplierStore.Line latest(List<SupplierStore.Line> costs, String ingredient) {
    SupplierStore.Line found = null;
    String wanted = ingredient.trim().toLowerCase(Locale.ROOT);
    for (SupplierStore.Line line : costs) {
      if (!"confirmed".equals(line.status())) continue;
      if (!line.item().trim().toLowerCase(Locale.ROOT).equals(wanted)) continue;
      if (found == null || line.id() > found.id()) found = line;
    }
    return found;
  }

  private static BigDecimal inBase(String quantity, String unit, String baseUnit) {
    BigDecimal qty = money(quantity);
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

  static BigDecimal money(String raw) {
    if (raw == null) return null;
    String cleaned = raw.replace("€", "").replace("GEL", "").replace("₾", "").trim().replace(" ", "").replace(',', '.');
    if (cleaned.isEmpty()) return null;
    try {
      return new BigDecimal(cleaned);
    } catch (NumberFormatException error) {
      return null;
    }
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }
}
