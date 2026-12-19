package qr.analytics;

import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class GoogleConnectionController {
  private final GoogleConnectionService connections;

  public GoogleConnectionController(GoogleConnectionService connections) {
    this.connections = connections;
  }

  @GetMapping("/internal/google/status")
  public ResponseEntity<Map<String, Object>> status(@RequestParam String company) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(connections.status(company));
  }

  @PostMapping("/internal/google/connect")
  public ResponseEntity<?> connect(
      @RequestParam String company,
      @RequestParam(defaultValue = "") String accountId,
      @RequestParam String locationId,
      @RequestParam String refreshToken,
      @RequestParam String accessToken,
      @RequestParam(defaultValue = "0") long expiresAt) {
    try {
      return ResponseEntity.ok()
          .cacheControl(CacheControl.noStore())
          .body(connections.connect(company, accountId, locationId, refreshToken, accessToken, expiresAt));
    } catch (IllegalArgumentException error) {
      return ResponseEntity.badRequest().body(Map.of("message", error.getMessage()));
    }
  }

  @PostMapping("/internal/google/revoke")
  public ResponseEntity<Map<String, Object>> revoke(@RequestParam String company) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(connections.revoke(company));
  }
}
