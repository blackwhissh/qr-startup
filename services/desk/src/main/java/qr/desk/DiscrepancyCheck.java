package qr.desk;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** QR-76: flag known menu and bill price mismatches. Never changes a price. */
public final class DiscrepancyCheck {
  private DiscrepancyCheck() {}

  public record Flag(String receiptId, String itemId, String charged, String expected, String reason) {}

  public static List<Flag> compare(List<PosStore.Receipt> receipts, Map<String, String> publishedPrices) {
    List<Flag> flags = new ArrayList<>();
    if (receipts == null) return flags;
    for (PosStore.Receipt receipt : receipts) {
      if (!"sale".equals(receipt.kind())) continue;
      String priceText = publishedPrices == null ? null : publishedPrices.get(receipt.itemId());
      BigDecimal unit = RecipeStore.money(priceText);
      BigDecimal quantity = RecipeStore.money(receipt.quantity());
      BigDecimal charged = RecipeStore.money(receipt.amount());
      BigDecimal discount = RecipeStore.money(blankToZero(receipt.discount()));
      if (unit == null || quantity == null || charged == null || discount == null) continue;
      BigDecimal menuTotal = unit.multiply(quantity).setScale(2, RoundingMode.HALF_UP);
      BigDecimal expected = menuTotal.subtract(discount).setScale(2, RoundingMode.HALF_UP);
      if (discount.signum() > 0 && charged.compareTo(expected) == 0) continue;
      if (charged.compareTo(menuTotal) == 0 && discount.signum() == 0) continue;
      flags.add(
          new Flag(
              receipt.receiptId(),
              receipt.itemId(),
              charged.toPlainString(),
              (discount.signum() > 0 ? expected : menuTotal).toPlainString(),
              "Price differs from the published menu"));
    }
    return flags;
  }

  private static String blankToZero(String raw) {
    return raw == null || raw.isBlank() ? "0" : raw;
  }
}
