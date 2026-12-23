package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** QR-78: recovery cannot exceed surplus, and savings stay separate from revenue. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-waste;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class WasteLogTest {
  @Autowired private WasteStore waste;
  @Autowired private SupplierStore suppliers;

  @Test
  void recoveryCannotExceedSurplusAndSavingsStayLabeled() {
    suppliers.importSample("waste-cafe", "Flour,1,kg,2.00,https://supplier.example/flour\n");
    assertThat(waste.log("waste-cafe", "Flour", "500", "g", "surplus")).isTrue();
    assertThat(waste.log("waste-cafe", "Flour", "600", "g", "recovery")).isFalse();
    assertThat(waste.log("waste-cafe", "Flour", "200", "g", "recovery")).isTrue();
    assertThat(waste.log("waste-cafe", "Flour", "300", "g", "disposal")).isTrue();
    assertThat(waste.log("waste-cafe", "Flour", "1", "g", "disposal")).isFalse();

    WasteStore.Entry recovered =
        waste.entries("waste-cafe", suppliers.confirmed("waste-cafe")).stream()
            .filter(entry -> "recovery".equals(entry.action()))
            .findFirst()
            .orElseThrow();
    assertThat(recovered.saved()).isEqualTo("0.40");
    assertThat(waste.entries("waste-cafe", suppliers.confirmed("waste-cafe")))
        .filteredOn(entry -> !"recovery".equals(entry.action()))
        .allMatch(entry -> entry.saved().isEmpty());
  }
}
