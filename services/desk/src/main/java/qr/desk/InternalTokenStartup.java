package qr.desk;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Fail fast when the shared service token is blank (QR-14). */
@Component
@Order(0)
public class InternalTokenStartup implements ApplicationRunner {
  private final String token;

  public InternalTokenStartup(@Value("${internal.token:}") String token) {
    this.token = token == null ? "" : token;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (token.isBlank()) {
      throw new IllegalStateException("Set INTERNAL_TOKEN before starting");
    }
  }
}
