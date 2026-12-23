package qr.analytics;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AssistController {
  private static final Pattern BRAND = Pattern.compile("[a-z0-9-]{1,40}");
  private static final Pattern PLACEMENT = Pattern.compile("[a-z0-9]{12}");
  private static final Pattern REQUEST = Pattern.compile("[A-Za-z0-9-]{8,64}");
  private static final int PER_MINUTE = 8;

  private final AssistStore store;
  private final CompanyRepository companies;
  private final ServiceLookup services;
  private final Map<String, ArrayDeque<Long>> hits = new ConcurrentHashMap<>();

  public AssistController(AssistStore store, CompanyRepository companies, ServiceLookup services) {
    this.store = store;
    this.companies = companies;
    this.services = services;
  }

  @PostMapping("/api/assist")
  public ResponseEntity<?> create(@RequestBody Incoming body) {
    if (body == null) return ResponseEntity.badRequest().build();
    String brand = body.brand() == null ? "" : body.brand();
    String placementId = body.placementId() == null ? "" : body.placementId();
    String kind = body.kind() == null ? "" : body.kind();
    String requestId = body.requestId() == null ? "" : body.requestId();
    if (!BRAND.matcher(brand).matches()
        || !PLACEMENT.matcher(placementId).matches()
        || !REQUEST.matcher(requestId).matches()
        || !(kind.equals("bill") || kind.equals("help") || kind.equals("issue"))) {
      return ResponseEntity.badRequest().build();
    }
    Company company = companies.findBySlug(brand).orElse(null);
    if (company == null) return ResponseEntity.badRequest().build();
    ServiceLookup.Status service = services.find(brand, placementId);
    if (!service.table() || service.paused()) {
      return ResponseEntity.badRequest().body(Map.of("status", "unavailable"));
    }
    if (!service.open()) {
      return ResponseEntity.ok(
          Map.of(
              "status",
              "closed",
              "fallback",
              service.fallback() == null ? "" : service.fallback(),
              "phone",
              service.phone() == null ? "" : service.phone()));
    }
    if (store.countOpen(brand, placementId, kind) == 0 && !allow(placementId)) {
      return ResponseEntity.status(429).body(Map.of("status", "limited"));
    }
    AssistStore.Saved saved = store.accept(company.id(), brand, placementId, kind, requestId);
    return ResponseEntity.ok(
        Map.of(
            "status",
            "accepted",
            "id",
            saved.id(),
            "kind",
            saved.kind(),
            "duplicate",
            saved.duplicate()));
  }

  @GetMapping("/internal/assist/{slug}")
  public List<AssistStore.Row> list(@PathVariable String slug) {
    return store.openFor(slug);
  }

  private boolean allow(String placementId) {
    long now = System.currentTimeMillis();
    ArrayDeque<Long> recent = hits.computeIfAbsent(placementId, key -> new ArrayDeque<>());
    synchronized (recent) {
      while (!recent.isEmpty() && now - recent.peekFirst() > 60_000) recent.removeFirst();
      if (recent.size() >= PER_MINUTE) return false;
      recent.addLast(now);
    }
    if (hits.size() > 5_000) hits.clear();
    return true;
  }

  public record Incoming(String brand, String placementId, String kind, String requestId) {}
}
