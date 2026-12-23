package qr.analytics;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class EventController {
  private static final Pattern BRAND = Pattern.compile("[a-z0-9-]{1,40}");
  private static final Pattern TOKEN = Pattern.compile("[a-z0-9-]{0,40}");
  private static final Pattern ITEM = Pattern.compile("item:[a-z0-9-]{1,32}");
  private static final Pattern LANG = Pattern.compile("[a-z]{0,2}");
  private static final Pattern VISITOR = Pattern.compile("[A-Za-z0-9-]{8,64}");
  private static final Pattern PLACEMENT = Pattern.compile("[a-z0-9]{0,32}");
  private static final Pattern REQUEST = Pattern.compile("[A-Za-z0-9-]{0,64}");
  private static final int PER_MINUTE = 40;

  private final EventStore store;
  private final CompanyRepository companies;
  private final PlacementLookup placements;
  private final Map<String, ArrayDeque<Long>> hits = new ConcurrentHashMap<>();

  public EventController(EventStore store, CompanyRepository companies, PlacementLookup placements) {
    this.store = store;
    this.companies = companies;
    this.placements = placements;
  }

  @PostMapping("/api/events")
  public ResponseEntity<Void> create(@RequestBody EventStore.IncomingEvent event) {
    EventStore.IncomingEvent clean = clean(event);
    if (clean == null || !allow(clean.visitor())) {
      return ResponseEntity.badRequest().build();
    }
    Company company = companies.findBySlug(clean.brand()).orElse(null);
    if (company == null) return ResponseEntity.badRequest().build();
    store.save(company.id(), clean, Instant.now());
    return ResponseEntity.noContent().build();
  }

  private boolean allow(String visitor) {
    long now = System.currentTimeMillis();
    ArrayDeque<Long> recent = hits.computeIfAbsent(visitor, key -> new ArrayDeque<>());
    synchronized (recent) {
      while (!recent.isEmpty() && now - recent.peekFirst() > 60_000) recent.removeFirst();
      if (recent.size() >= PER_MINUTE) return false;
      recent.addLast(now);
    }
    if (hits.size() > 5_000) hits.clear();
    return true;
  }

  private EventStore.IncomingEvent clean(EventStore.IncomingEvent event) {
    if (event == null) return null;
    String brand = event.brand() == null ? "" : event.brand();
    String entry = event.entry() == null ? "" : event.entry();
    String kind = event.kind() == null ? "" : event.kind();
    String target = event.target() == null ? "" : event.target();
    String lang = event.lang() == null ? "" : event.lang();
    String device = event.device() == null ? "" : event.device();
    String visitor = event.visitor() == null ? "" : event.visitor();
    String placementId = event.placementId() == null ? "" : event.placementId();
    String requestId = event.requestId() == null ? "" : event.requestId();
    if (!BRAND.matcher(brand).matches()) return null;
    if (!entry.equals("menu") && !entry.equals("review")) return null;
    if (!kind.equals("scan") && !kind.equals("click")) return null;
    if (!TOKEN.matcher(target).matches() && !(kind.equals("click") && ITEM.matcher(target).matches())) return null;
    if (!LANG.matcher(lang).matches()) return null;
    if (!device.equals("phone") && !device.equals("desk")) return null;
    if (!VISITOR.matcher(visitor).matches()) return null;
    if (!PLACEMENT.matcher(placementId).matches()) return null;
    if (!REQUEST.matcher(requestId).matches()) return null;
    if (kind.equals("scan") && !target.isEmpty()) return null;
    PlacementLookup.Snapshot snapshot = placements.find(brand, placementId);
    return new EventStore.IncomingEvent(
        brand,
        entry,
        kind,
        target,
        lang,
        device,
        visitor,
        placementId,
        requestId,
        Integer.valueOf(snapshot.revision()),
        snapshot.label(),
        snapshot.campaign(),
        snapshot.destination(),
        snapshot.state());
  }
}