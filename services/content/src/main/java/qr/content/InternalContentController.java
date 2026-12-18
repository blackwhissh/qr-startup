package qr.content;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class InternalContentController {
  private final CompanyRepository companies;
  private final BusinessService businesses;
  private final ProfileStore profiles;

  public InternalContentController(CompanyRepository companies, BusinessService businesses, ProfileStore profiles) {
    this.companies = companies;
    this.businesses = businesses;
    this.profiles = profiles;
  }

  @GetMapping("/internal/companies")
  public ResponseEntity<?> list() {
    return ResponseEntity.ok(companies.list());
  }

  @GetMapping("/internal/companies/{slug}")
  public ResponseEntity<Company> one(@PathVariable String slug) {
    return companies.findBySlug(slug).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
  }

  @PostMapping("/internal/companies")
  public BusinessService.Created create(@RequestBody BusinessService.Draft draft) {
    return businesses.create(draft);
  }

  @DeleteMapping("/internal/companies/{slug}")
  public ResponseEntity<Void> delete(@PathVariable String slug) {
    businesses.delete(slug);
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/internal/profiles/{slug}")
  public BrandProfile profile(@PathVariable String slug) {
    return profiles.load(slug);
  }

  @PutMapping("/internal/profiles/{slug}")
  public Warning save(@PathVariable String slug, @RequestBody BrandProfile profile) {
    return new Warning(profiles.save(slug, profile));
  }

  @ExceptionHandler(ConflictException.class)
  public ResponseEntity<Warning> conflict(ConflictException error) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(new Warning(error.getMessage()));
  }

  @ExceptionHandler(BusinessService.ManageException.class)
  public ResponseEntity<Warning> rejected(BusinessService.ManageException error) {
    return ResponseEntity.badRequest().body(new Warning(error.getMessage()));
  }

  public record Warning(String warning) {}
}
