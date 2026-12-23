package qr.desk;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** QR-77: traceable profit exceptions. Missing data suppresses the alert. */
public final class ProfitLeak {
  private ProfitLeak() {}

  public record ExceptionRow(String kind, String record, String href, String detail) {}

  public static List<ExceptionRow> scan(
      String slug,
      List<PosStore.Receipt> receipts,
      Map<String, String> publishedPrices,
      List<RecipeStore.Estimate> margins) {
    List<ExceptionRow> rows = new ArrayList<>();
    if (receipts != null) {
      for (PosStore.Receipt receipt : receipts) {
        if ("refund".equals(receipt.kind()) && RecipeStore.money(receipt.refund()) != null) {
          rows.add(
              new ExceptionRow(
                  "Refund",
                  receipt.receiptId(),
                  "/manage/pos?slug=" + slug,
                  "Refund " + receipt.refund() + " on " + receipt.itemId()));
          continue;
        }
        if (!"sale".equals(receipt.kind()) && !"discount".equals(receipt.kind())) continue;
        BigDecimal discount = RecipeStore.money(blankToZero(receipt.discount()));
        if (discount == null || discount.signum() <= 0) continue;
        String priceText = publishedPrices == null ? null : publishedPrices.get(receipt.itemId());
        BigDecimal unit = RecipeStore.money(priceText);
        BigDecimal quantity = RecipeStore.money(receipt.quantity());
        BigDecimal charged = RecipeStore.money(receipt.amount());
        if (unit == null || quantity == null || charged == null) continue;
        BigDecimal expected =
            unit.multiply(quantity).subtract(discount).setScale(2, RoundingMode.HALF_UP);
        if (charged.compareTo(expected) == 0) continue;
        rows.add(
            new ExceptionRow(
                "Discount",
                receipt.receiptId(),
                "/manage/pos?slug=" + slug,
                "Discount " + discount.toPlainString() + " does not match the published price"));
      }
    }
    if (margins != null) {
      for (RecipeStore.Estimate estimate : margins) {
        if (!estimate.known()) continue;
        BigDecimal margin = RecipeStore.money(estimate.margin());
        if (margin == null || margin.signum() >= 0) continue;
        rows.add(
            new ExceptionRow(
                "Margin",
                estimate.dishId(),
                "/manage/margins?slug=" + slug,
                estimate.dishName() + " margin " + estimate.margin()));
      }
    }
    return rows;
  }

  private static String blankToZero(String raw) {
    return raw == null || raw.isBlank() ? "0" : raw;
  }
}
