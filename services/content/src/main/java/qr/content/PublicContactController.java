package qr.content;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PublicContactController {
  private final String contact;

  public PublicContactController(@Value("${karte.public-contact:}") String contact) {
    this.contact = contact == null ? "" : contact.trim();
  }

  @GetMapping("/public-contact.json")
  public ResponseEntity<?> contact() {
    String value = contact.isBlank() ? "hello@karte.local" : contact;
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(Map.of("contact", value, "configured", !contact.isBlank()));
  }
}
