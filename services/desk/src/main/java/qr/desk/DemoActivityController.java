package qr.desk;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Operator-only walkthrough observations — separate from restaurant event/review metrics (QR-23). */
@RestController
public class DemoActivityController {
  private final ManageAuth auth;
  private final AnalyticsClient analytics;

  public DemoActivityController(ManageAuth auth, AnalyticsClient analytics) {
    this.auth = auth;
    this.analytics = analytics;
  }

  private boolean operator(HttpServletRequest request) {
    Account account = auth.current(request);
    return account != null && account.operator();
  }

  @GetMapping("/manage/demo-activity")
  public ResponseEntity<?> activity(HttpServletRequest request) {
    if (!operator(request)) return ResponseEntity.status(403).build();
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.TEXT_HTML)
        .body(new ClassPathResource("demo-activity.html"));
  }

  @GetMapping("/manage/demo-activity/data")
  public ResponseEntity<?> data(HttpServletRequest request) {
    if (!operator(request)) return ResponseEntity.status(403).build();
    String report = analytics.http().get().uri("/internal/demo/report").retrieve().body(String.class);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_JSON).body(report);
  }
}
