package qr.content;

import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AssistStatusController {
  private final CompanyRepository companies;
  private final PlacementStore placements;
  private final ProfileStore profiles;

  public AssistStatusController(
      CompanyRepository companies, PlacementStore placements, ProfileStore profiles) {
    this.companies = companies;
    this.placements = placements;
    this.profiles = profiles;
  }

  @GetMapping("/internal/service/{slug}")
  public ResponseEntity<Status> status(
      @PathVariable String slug, @RequestParam(defaultValue = "") String placement) {
    if (companies.findBySlug(slug).isEmpty()) return ResponseEntity.notFound().build();
    String json = profiles.liveDocument(slug);
    String phone = ServiceHours.phone(json);
    boolean open = ServiceHours.open(json, Instant.now());
    PlacementStore.Placement code = placements.find(placement).orElse(null);
    boolean owned = code != null && slug.equals(code.companySlug());
    boolean table =
        owned
            && !code.paused()
            && code.destination() != null
            && code.destination().contains("entry=menu");
    return ResponseEntity.ok(
        new Status(table, owned && code.paused(), open, ServiceHours.fallback(phone), phone));
  }

  public record Status(boolean table, boolean paused, boolean open, String fallback, String phone) {}
}
