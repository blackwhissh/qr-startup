package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** QR-73: equivalent units compare, ambiguous lines wait, duplicates do nothing. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-suppliers;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class SupplierPriceTest {
  @Autowired private SupplierStore suppliers;

  @Test
  void equivalentUnitsCompareAmbiguousLinesWaitAndDuplicateImportDoesNothing() {
    String sample =
        """
        Flour,1,kg,2.00,https://supplier.example/a
        Flour,1000,g,2.00,https://supplier.example/b
        Flour,1,sack,2.00,https://supplier.example/c
        """;
    assertThat(suppliers.importSample("supply-cafe", sample)).isTrue();
    List<SupplierStore.Line> confirmed = suppliers.confirmed("supply-cafe");
    assertThat(confirmed).hasSize(2);
    assertThat(confirmed.get(0).unitPrice()).isEqualTo("2");
    assertThat(confirmed.get(1).unitPrice()).isEqualTo("2");
    assertThat(confirmed.get(0).baseUnit()).isEqualTo("kg");
    assertThat(confirmed.get(1).baseUnit()).isEqualTo("kg");
    assertThat(suppliers.pending("supply-cafe")).hasSize(1);
    assertThat(suppliers.pending("supply-cafe").getFirst().unit()).isEqualTo("sack");

    int before = suppliers.lineCount("supply-cafe");
    assertThat(suppliers.importSample("supply-cafe", sample)).isFalse();
    assertThat(suppliers.lineCount("supply-cafe")).isEqualTo(before);

    long pendingId = suppliers.pending("supply-cafe").getFirst().id();
    assertThat(suppliers.confirm("supply-cafe", pendingId, "kg")).isTrue();
    assertThat(suppliers.pending("supply-cafe")).isEmpty();
    assertThat(suppliers.confirmed("supply-cafe")).hasSize(3);
    assertThat(suppliers.confirmed("supply-cafe").get(2).unitPrice()).isEqualTo("2");
  }
}
