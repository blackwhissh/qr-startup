package qr.analytics;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReviewController {
  private final ReviewService reviews;

  public ReviewController(ReviewService reviews) {
    this.reviews = reviews;
  }

  @GetMapping("/api/reviews")
  public ResponseEntity<?> list(
      @RequestParam String company,
      @RequestParam(defaultValue = "28") int days,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(defaultValue = "0") int stars,
      @RequestParam(defaultValue = "any") String reply,
      @RequestParam(defaultValue = "any") String text,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "newest") String sort) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(
            reviews.page(
                company,
                Math.max(1, Math.min(days, 90)),
                AnalyticsService.day(from),
                AnalyticsService.day(to),
                stars,
                reply,
                text,
                q,
                sort));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<String> badRequest(IllegalArgumentException ex) {
    String message = ex.getMessage() == null ? "Choose a real date range." : ex.getMessage();
    return ResponseEntity.badRequest().contentType(MediaType.TEXT_PLAIN).body(message);
  }

  @PostMapping("/api/reviews/sync")
  public ResponseEntity<?> sync(@RequestParam String company) {
    ReviewSyncService.SyncResult result = reviews.sync(company);
    if (result.disconnected()) {
      return ResponseEntity.badRequest().body(result);
    }
    if (!result.ok()) {
      return ResponseEntity.internalServerError().body(result);
    }
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
  }
}
