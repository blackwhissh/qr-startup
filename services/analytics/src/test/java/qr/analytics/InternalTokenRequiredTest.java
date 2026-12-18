package qr.analytics;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class InternalTokenRequiredTest {
  @Test
  void blankTokenPreventsStartup() {
    assertThatThrownBy(() -> new InternalTokenFilter(""))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("INTERNAL_TOKEN");
    assertThatThrownBy(() -> new InternalTokenFilter("   "))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("INTERNAL_TOKEN");
  }
}
