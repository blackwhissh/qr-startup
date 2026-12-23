package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** QR-75: replayed receipts store once, and unsupported rows stay visible. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-pos;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class PosReceiptTest {
  @Autowired private PosStore receipts;

  @Test
  void replayStoresEachReceiptOnceAndKeepsUnsupportedRows() {
    String sample =
        """
        R-100,2026-12-22T12:00:00Z,espresso,1,2.60,sale,0,0
        R-101,2026-12-22T12:05:00Z,espresso,1,2.60,refund,0,2.60
        R-102,2026-12-22T12:06:00Z,,1,2.60,sale,0,0
        not-a-receipt
        """;
    PosStore.ImportResult first = receipts.importSample("pos-cafe", sample);
    assertThat(first.stored()).isEqualTo(2);
    assertThat(first.unsupported()).isEqualTo(2);
    assertThat(receipts.mapped("pos-cafe")).hasSize(2);
    assertThat(receipts.unsupported("pos-cafe")).hasSize(2);
    assertThat(receipts.mapped("pos-cafe").get(1).kind()).isEqualTo("refund");

    PosStore.ImportResult replay = receipts.importSample("pos-cafe", sample);
    assertThat(replay.stored()).isZero();
    assertThat(replay.replayed()).isEqualTo(4);
    assertThat(receipts.count("pos-cafe")).isEqualTo(4);
    assertThat(receipts.unsupported("pos-cafe")).extracting(PosStore.Receipt::raw).contains("not-a-receipt");
  }
}
