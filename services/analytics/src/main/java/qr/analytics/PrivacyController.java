package qr.analytics;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PrivacyController {
  private final PrivacyService privacy;

  public PrivacyController(PrivacyService privacy) {
    this.privacy = privacy;
  }

  @GetMapping("/internal/privacy/export")
  public ResponseEntity<?> export(@RequestParam String company) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(privacy.exportCompany(company));
  }

  @PostMapping("/internal/privacy/purge")
  public ResponseEntity<?> purge(@RequestParam String company) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(privacy.purgeCompany(company));
  }

  @PostMapping("/internal/privacy/expire")
  public ResponseEntity<?> expire() {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(privacy.expire());
  }
}
