package qr.content;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PlacementController {
  private final PlacementStore placements;
  private final CompanyRepository companies;

  public PlacementController(PlacementStore placements, CompanyRepository companies) {
    this.placements = placements;
    this.companies = companies;
  }

  @GetMapping("/q/{id}")
  public ResponseEntity<String> open(@PathVariable String id) {
    PlacementStore.Placement placement = placements.find(id).orElse(null);
    if (placement == null) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND)
          .contentType(MediaType.TEXT_PLAIN)
          .body("This code is not registered.");
    }
    if (placement.paused()) {
      return ResponseEntity.ok()
          .contentType(MediaType.TEXT_HTML)
          .body(
              "<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\"><title>Paused</title></head>"
                  + "<body><p>This card is paused.</p></body></html>");
    }
    if (!PlacementStore.safeDestination(placement.destination())) {
      return ResponseEntity.status(HttpStatus.CONFLICT)
          .contentType(MediaType.TEXT_PLAIN)
          .body("This code cannot open that page.");
    }
    return ResponseEntity.status(HttpStatus.FOUND).header("Location", placement.destination()).build();
  }

  @GetMapping("/internal/placement-codes/{id}")
  public ResponseEntity<PlacementStore.Placement> one(@PathVariable String id) {
    return placements.find(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
  }

  @GetMapping("/internal/placements/{slug}")
  public ResponseEntity<?> list(@PathVariable String slug) {
    if (companies.findBySlug(slug).isEmpty()) return ResponseEntity.notFound().build();
    return ResponseEntity.ok(placements.list(slug));
  }

  @PostMapping("/internal/placements/{slug}")
  public PlacementStore.Placement create(@PathVariable String slug, @RequestBody CreateRequest body) {
    requireCompany(slug);
    return placements.create(slug, body == null ? "" : body.kind(), body == null ? "" : body.campaign(), body == null ? "" : body.label());
  }

  @PostMapping("/internal/placements/{slug}/{id}/pause")
  public PlacementStore.Placement pause(
      @PathVariable String slug, @PathVariable String id, @RequestBody PauseRequest body) {
    requireCompany(slug);
    boolean paused = body != null && Boolean.TRUE.equals(body.paused());
    return placements.setPaused(slug, id, paused);
  }

  @PostMapping("/internal/placements/{slug}/{id}/reassign")
  public PlacementStore.Placement reassign(
      @PathVariable String slug, @PathVariable String id, @RequestBody CreateRequest body) {
    requireCompany(slug);
    return placements.reassign(
        slug,
        id,
        body == null ? "" : body.kind(),
        body == null ? "" : body.campaign(),
        body == null ? "" : body.label());
  }

  private void requireCompany(String slug) {
    if (companies.findBySlug(slug).isEmpty()) {
      throw new BusinessService.ManageException("That business was not found.");
    }
  }

  public record CreateRequest(String kind, String campaign, String label) {}

  public record PauseRequest(Boolean paused) {}

  @ExceptionHandler(BusinessService.ManageException.class)
  public ResponseEntity<InternalContentController.Warning> rejected(BusinessService.ManageException error) {
    return ResponseEntity.badRequest().body(new InternalContentController.Warning(error.getMessage()));
  }
}
