package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** QR-77: exceptions link to a record, and missing data suppresses the alert. */
class ProfitLeakTest {
  @Test
  void linksExceptionsAndSuppressesMissingPrices() {
    PosStore.Receipt refund =
        new PosStore.Receipt(1, "R-9", "2026-12-22T12:00:00Z", "espresso", "1", "2.60", "refund", "0", "2.60", "mapped", "");
    PosStore.Receipt unexplained =
        new PosStore.Receipt(2, "R-8", "2026-12-22T12:01:00Z", "espresso", "1", "2.60", "sale", "0.40", "0", "mapped", "");
    PosStore.Receipt authorized =
        new PosStore.Receipt(3, "R-7", "2026-12-22T12:02:00Z", "espresso", "1", "2.20", "sale", "0.40", "0", "mapped", "");
    PosStore.Receipt missingPrice =
        new PosStore.Receipt(4, "R-6", "2026-12-22T12:03:00Z", "unknown", "1", "1.00", "sale", "0.40", "0", "mapped", "");
    RecipeStore.Estimate negative =
        new RecipeStore.Estimate("suppe", "Suppe", "3,00 €", "-0.40", "Estimate · 2026-12-22", true);
    RecipeStore.Estimate unknown =
        new RecipeStore.Estimate("kuchen", "Kuchen", "4,00 €", "", "Cost unknown", false);

    List<ProfitLeak.ExceptionRow> rows =
        ProfitLeak.scan(
            "leak-cafe",
            List.of(refund, unexplained, authorized, missingPrice),
            Map.of("espresso", "2,60 €"),
            List.of(negative, unknown));

    assertThat(rows).extracting(ProfitLeak.ExceptionRow::record).containsExactly("R-9", "R-8", "suppe");
    assertThat(rows).extracting(ProfitLeak.ExceptionRow::href)
        .containsExactly("/manage/pos?slug=leak-cafe", "/manage/pos?slug=leak-cafe", "/manage/margins?slug=leak-cafe");
    assertThat(rows).noneMatch(row -> row.detail().toLowerCase().contains("staff"));
  }
}
