package qr.analytics;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CompanyAdminController {
  private final CompanyRepository companies;

  public CompanyAdminController(CompanyRepository companies) {
    this.companies = companies;
  }

  @PostMapping("/internal/companies")
  public ResponseEntity<Void> register(@RequestBody Registration registration) {
    if (registration == null || registration.slug() == null || !registration.slug().matches("[a-z0-9-]{2,40}")) {
      return ResponseEntity.badRequest().build();
    }
    Company existing = companies.findBySlug(registration.slug()).orElse(null);
    if (existing == null) {
      companies.insert(
          registration.slug(),
          blank(registration.name(), registration.slug()),
          blank(registration.category(), "hospitality"),
          blank(registration.timezone(), "Europe/Berlin"),
          blank(registration.locale(), "de"));
      return ResponseEntity.noContent().build();
    }
    if (registration.name() != null && !registration.name().isBlank()) {
      companies.rename(existing.id(), registration.name().trim());
    }
    return ResponseEntity.noContent().build();
  }

  @PutMapping("/internal/companies/{slug}")
  public ResponseEntity<Void> rename(@PathVariable String slug, @RequestBody Name body) {
    Company company = companies.findBySlug(slug).orElse(null);
    if (company == null) return ResponseEntity.notFound().build();
    if (body == null || body.name() == null || body.name().isBlank()) return ResponseEntity.badRequest().build();
    companies.rename(company.id(), body.name().trim());
    return ResponseEntity.noContent().build();
  }

  @DeleteMapping("/internal/companies/{slug}")
  public ResponseEntity<Void> delete(@PathVariable String slug) {
    companies.deleteBySlug(slug);
    return ResponseEntity.noContent().build();
  }

  private static String blank(String value, String fallback) {
    return value == null || value.isBlank() ? fallback : value.trim();
  }

  public record Registration(String slug, String name, String category, String timezone, String locale) {}

  public record Name(String name) {}
}
