package qr.content;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class LindenSeed implements ApplicationRunner {
  private final CompanyRepository companies;

  public LindenSeed(CompanyRepository companies) {
    this.companies = companies;
  }

  @Override
  public void run(ApplicationArguments args) {
    companies.upsertSeed("cafe", "Linden Café", "cafe", "Europe/Berlin", "de");
  }
}
