package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** QR-74: known recipes reconcile, missing costs hide the margin, estimates are labeled and dated. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-margins;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class RecipeMarginTest {
  @Autowired private RecipeStore recipes;
  @Autowired private SupplierStore suppliers;

  @Test
  void knownRecipeReconcilesAndMissingCostHidesTheMargin() {
    suppliers.importSample("margin-cafe", "Flour,1,kg,2.00,https://supplier.example/flour\n");
    recipes.add("margin-cafe", "granola-joghurt", "Granola und Joghurt", "Flour", "500", "g");
    recipes.add("margin-cafe", "suppe-woche", "Suppe der Woche", "Stock", "1", "l");
    assertThat(recipes.estimates("margin-cafe", Map.of("granola-joghurt", "6,50 €"), suppliers.confirmed("margin-cafe")))
        .isEmpty();

    recipes.approve("margin-cafe", "granola-joghurt");
    recipes.approve("margin-cafe", "suppe-woche");
    List<RecipeStore.Estimate> rows =
        recipes.estimates(
            "margin-cafe",
            Map.of("granola-joghurt", "6,50 €", "suppe-woche", "8,00 €"),
            suppliers.confirmed("margin-cafe"));
    assertThat(rows).hasSize(2);
    RecipeStore.Estimate known = rows.get(0);
    assertThat(known.known()).isTrue();
    assertThat(known.margin()).isEqualTo("5.50");
    assertThat(known.label()).startsWith("Estimate · ");
    assertThat(known.label()).contains(java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString());
    RecipeStore.Estimate missing = rows.get(1);
    assertThat(missing.known()).isFalse();
    assertThat(missing.margin()).isEmpty();
    assertThat(missing.label()).isEqualTo("Cost unknown");
  }
}
