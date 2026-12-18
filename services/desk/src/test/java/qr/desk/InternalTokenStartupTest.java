package qr.desk;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

class InternalTokenStartupTest {
  @Test
  void blankTokenPreventsStartup() {
    InternalTokenStartup blank = new InternalTokenStartup("");
    assertThatThrownBy(() -> blank.run(new DefaultApplicationArguments()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("INTERNAL_TOKEN");

    InternalTokenStartup whitespace = new InternalTokenStartup("  ");
    assertThatThrownBy(() -> whitespace.run(new DefaultApplicationArguments()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("INTERNAL_TOKEN");
  }

  @Test
  void nonBlankTokenAllowsStartup() {
    InternalTokenStartup ok = new InternalTokenStartup("test-internal-token");
    assertThatCode(() -> ok.run(new DefaultApplicationArguments())).doesNotThrowAnyException();
  }
}
