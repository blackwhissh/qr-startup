package qr.desk;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BillingWebhookController {
  private final SubscriptionService subscriptions;

  public BillingWebhookController(SubscriptionService subscriptions) {
    this.subscriptions = subscriptions;
  }

  @PostMapping(value = "/api/billing/webhook", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<Map<String, String>> receive(
      @RequestBody String body,
      @RequestHeader(value = "X-Karte-Signature", required = false) String signature) {
    if (!subscriptions.signatureOk(body, signature)) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "The signature did not match."));
    }
    SubscriptionService.ApplyResult result = subscriptions.apply(body);
    if (!result.accepted()) {
      return ResponseEntity.badRequest().body(Map.of("error", result.outcome()));
    }
    return ResponseEntity.ok(Map.of("outcome", result.outcome()));
  }
}
