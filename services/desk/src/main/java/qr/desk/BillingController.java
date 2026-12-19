package qr.desk;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class BillingController {
  private final ManageAuth auth;
  private final AccessPolicy access;
  private final EntitlementService entitlements;
  private final PlanCatalog plans;

  public BillingController(
      ManageAuth auth, AccessPolicy access, EntitlementService entitlements, PlanCatalog plans) {
    this.auth = auth;
    this.access = access;
    this.entitlements = entitlements;
    this.plans = plans;
  }

  @GetMapping(value = "/api/billing/plan", produces = MediaType.APPLICATION_JSON_VALUE)
  public Map<String, Object> plan(HttpServletRequest request, @RequestParam String slug) {
    requireBilling(request, slug);
    EntitlementService.Plan plan = entitlements.planFor(slug);
    String name = plan == null ? "trial" : plan.name();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("plan", name);
    body.put("locations", entitlements.locationCount(slug));
    body.put("locationLimit", plans.locationLimit(name));
    body.put("trialExpired", entitlements.expired(slug));
    return body;
  }

  @PostMapping(value = "/api/billing/plan", produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<Map<String, String>> change(
      HttpServletRequest request, @RequestParam String slug, @RequestParam String plan) {
    requireBilling(request, slug);
    if (!auth.csrfOk(request)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    try {
      entitlements.changePlan(slug, plan);
    } catch (BusinessService.ManageException ex) {
      return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }
    return ResponseEntity.ok(Map.of("plan", plans.normalize(plan)));
  }

  @PostMapping(value = "/api/locations", produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<Map<String, String>> addLocation(
      HttpServletRequest request,
      @RequestParam String slug,
      @RequestParam String location,
      @RequestParam(required = false) String name) {
    requireBilling(request, slug);
    if (!auth.csrfOk(request)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    String next = location == null ? "" : location.trim();
    if (!next.matches("[a-z0-9-]{2,40}")) {
      return ResponseEntity.badRequest().body(Map.of("error", "Use a short location name."));
    }
    try {
      entitlements.addLocation(slug, next, name);
    } catch (BusinessService.ManageException ex) {
      return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
    }
    return ResponseEntity.ok(Map.of("location", next));
  }

  private void requireBilling(HttpServletRequest request, String slug) {
    Account account = auth.current(request);
    if (account == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    if (!account.operator() && !access.allows(account, slug, AccessPolicy.Capability.BILLING)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
  }
}
