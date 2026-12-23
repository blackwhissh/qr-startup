package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** QR-76: known mismatches are flagged and an authorized discount is left out. */
class DiscrepancyCheckTest {
  @Test
  void flagsAKnownMismatchAndLeavesAnAuthorizedDiscountOut() {
    PosStore.Receipt mismatch =
        new PosStore.Receipt(1, "R-1", "2026-12-22T12:00:00Z", "espresso", "1", "3.10", "sale", "0", "0", "mapped", "");
    PosStore.Receipt discounted =
        new PosStore.Receipt(2, "R-2", "2026-12-22T12:01:00Z", "espresso", "1", "2.10", "sale", "0.50", "0", "mapped", "");
    PosStore.Receipt matching =
        new PosStore.Receipt(3, "R-3", "2026-12-22T12:02:00Z", "espresso", "1", "2.60", "sale", "0", "0", "mapped", "");
    List<DiscrepancyCheck.Flag> flags =
        DiscrepancyCheck.compare(List.of(mismatch, discounted, matching), Map.of("espresso", "2,60 €"));
    assertThat(flags).hasSize(1);
    assertThat(flags.getFirst().receiptId()).isEqualTo("R-1");
    assertThat(flags.getFirst().charged()).isEqualTo("3.10");
    assertThat(flags.getFirst().expected()).isEqualTo("2.60");
    assertThat(flags.getFirst().reason()).isEqualTo("Price differs from the published menu");
  }
}
