package qr.analytics;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * QR-26 privacy limits using the QR-25 kit draft defaults (owner go/stop still pending):
 * guest events 90 days, demo observation 30 days, tenant export/purge scoped to one company.
 */
@Service
public class PrivacyService {
  private final CompanyRepository companies;
  private final EventStore events;
  private final ReviewStore reviews;
  private final org.springframework.jdbc.core.JdbcTemplate jdbc;
  private final int eventDays;
  private final int demoDays;

  public PrivacyService(
      CompanyRepository companies,
      EventStore events,
      ReviewStore reviews,
      org.springframework.jdbc.core.JdbcTemplate jdbc,
      @Value("${analytics.privacy.event-retention-days:90}") int eventDays,
      @Value("${analytics.privacy.demo-retention-days:30}") int demoDays) {
    this.companies = companies;
    this.events = events;
    this.reviews = reviews;
    this.jdbc = jdbc;
    this.eventDays = Math.max(1, eventDays);
    this.demoDays = Math.max(1, demoDays);
  }

  public Map<String, Object> exportCompany(String slug) {
    Company company = require(slug);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("slug", company.slug());
    out.put("name", company.name());
    out.put(
        "events",
        events.loadAll(company.id()).stream()
            .map(
                row ->
                    Map.of(
                        "at", row.at().toString(),
                        "kind", row.name(),
                        "visitor", row.actor(),
                        "placement", row.placement(),
                        "target", row.target() == null ? "" : row.target(),
                        "device", row.device(),
                        "language", row.language() == null ? "" : row.language()))
            .toList());
    out.put(
        "reviews",
        reviews.listAll(company.id()).stream()
            .map(
                row ->
                    Map.of(
                        "reviewId", row.reviewId(),
                        "reviewerName", row.reviewerName(),
                        "stars", row.stars(),
                        "comment", row.comment(),
                        "createdAt", row.createdAt(),
                        "source", row.source()))
            .toList());
    return out;
  }

  public Map<String, Object> purgeCompany(String slug) {
    Company company = require(slug);
    int eventCount = events.deleteByCompany(company.id());
    int reviewCount = reviews.deleteByCompany(company.id());
    return Map.of("slug", company.slug(), "eventsDeleted", eventCount, "reviewsDeleted", reviewCount);
  }

  public Map<String, Object> expire() {
    Instant now = Instant.now();
    long eventCut = now.minus(eventDays, ChronoUnit.DAYS).toEpochMilli();
    long demoCut = now.minus(demoDays, ChronoUnit.DAYS).toEpochMilli();
    int eventsDeleted = events.deleteOlderThan(eventCut);
    int demoDeleted = jdbc.update("delete from demo_events where observed_at < ?", demoCut);
    return Map.of(
        "eventRetentionDays", eventDays,
        "demoRetentionDays", demoDays,
        "eventsDeleted", eventsDeleted,
        "demoEventsDeleted", demoDeleted);
  }

  public int eventCount(String slug) {
    return events.count(require(slug).id());
  }

  private Company require(String slug) {
    if (slug == null || !slug.matches("[a-z0-9-]{2,40}")) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown company.");
    }
    return companies
        .findBySlug(slug)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown company."));
  }
}
