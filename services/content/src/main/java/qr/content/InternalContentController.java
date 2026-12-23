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
import org.springframework.web.bind.annotation.RequestHeader;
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

  @GetMapping("/internal/profiles/{slug}/published")
  public BrandProfile publishedProfile(@PathVariable String slug) {
    return profiles.loadPublished(slug);
  }

  @PutMapping("/internal/profiles/{slug}")
  public Warning save(
      @PathVariable String slug,
      @RequestBody BrandProfile profile,
      @RequestHeader(value = "X-Editor", required = false) String editor) {
    return new Warning(profiles.save(slug, profile, editor));
  }

  @PutMapping("/internal/profiles/{slug}/draft")
  public Warning saveDraft(
      @PathVariable String slug,
      @RequestBody BrandProfile profile,
      @RequestHeader(value = "X-Editor", required = false) String editor) {
    return new Warning(profiles.saveDraft(slug, profile, editor));
  }

  @GetMapping("/internal/profiles/{slug}/menu")
  public java.util.List<ProfileStore.MenuItem> liveMenu(@PathVariable String slug) {
    return profiles.liveMenu(slug);
  }

  @PostMapping("/internal/profiles/{slug}/availability")
  public Warning availability(
      @PathVariable String slug,
      @RequestBody AvailabilityRequest body,
      @RequestHeader(value = "X-Editor", required = false) String editor) {
    String itemId = body == null ? "" : body.itemId();
    boolean available = body != null && Boolean.TRUE.equals(body.available());
    return new Warning(profiles.setAvailability(slug, itemId, available, editor));
  }

  public record AvailabilityRequest(String itemId, Boolean available) {}

  @GetMapping("/internal/profiles/{slug}/passport")
  public java.util.List<ProfileStore.PassportItem> passport(@PathVariable String slug) {
    return profiles.passport(slug);
  }

  @PostMapping("/internal/profiles/{slug}/passport")
  public Warning savePassport(
      @PathVariable String slug,
      @RequestBody PassportRequest body,
      @RequestHeader(value = "X-Editor", required = false) String editor) {
    return new Warning(
        profiles.savePassport(
            slug,
            body == null ? "" : body.itemId(),
            body == null ? "" : body.englishName(),
            body != null && Boolean.TRUE.equals(body.approved()),
            body == null ? "unknown" : body.gluten(),
            body == null ? "" : body.supplier(),
            body == null ? "" : body.place(),
            body != null && Boolean.TRUE.equals(body.originApproved()),
            body == null ? "" : body.expires(),
            editor));
  }

  public record PassportRequest(
      String itemId,
      String englishName,
      Boolean approved,
      String gluten,
      String supplier,
      String place,
      Boolean originApproved,
      String expires) {}

  @GetMapping("/internal/profiles/{slug}/draft")
  public DraftStatus draft(@PathVariable String slug) {
    return new DraftStatus(profiles.hasDraft(slug));
  }

  public record DraftStatus(boolean draft) {}

  @GetMapping("/internal/profiles/{slug}/revisions")
  public java.util.List<BrandRevisionRepository.RevisionSummary> revisions(@PathVariable String slug) {
    return profiles.history(slug);
  }

  @PostMapping("/internal/profiles/{slug}/revert")
  public Warning revert(
      @PathVariable String slug,
      @RequestBody RevertRequest body,
      @RequestHeader(value = "X-Editor", required = false) String editor) {
    long target = body == null || body.revision() == null ? -1 : body.revision();
    Long expected = body == null ? null : body.expectedRevision();
    return new Warning(profiles.revert(slug, target, expected, editor));
  }

  public record RevertRequest(Long revision, Long expectedRevision) {}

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
