package qr.analytics;

import java.nio.charset.StandardCharsets;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AnalyticsController {
  private final AnalyticsService analytics;
  private final AnalyticsExportService exports;
  private final WeeklyReportService weekly;

  public AnalyticsController(
      AnalyticsService analytics, AnalyticsExportService exports, WeeklyReportService weekly) {
    this.analytics = analytics;
    this.exports = exports;
    this.weekly = weekly;
  }

  @GetMapping("/api/analytics/weekly")
  public ResponseEntity<?> weekly(@RequestParam String company) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(weekly.report(company));
  }

  @GetMapping("/api/analytics/menu-sample")
  public ResponseEntity<?> menuSample(@RequestParam String company) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(MenuSample.fromWeekly(weekly.report(company)));
  }

  @GetMapping("/api/analytics/weekly/export")
  public ResponseEntity<byte[]> weeklyExport(
      @RequestParam String company, @RequestParam(defaultValue = "pdf") String format) {
    WeeklyReportService.File file = weekly.export(company, format);
    return ResponseEntity.ok()
        .header("Content-Disposition", "attachment; filename=\"" + file.filename() + "\"")
        .contentType(org.springframework.http.MediaType.parseMediaType(file.mediaType()))
        .body(file.bytes());
  }

  @GetMapping("/api/companies")
  public ResponseEntity<?> companies() {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(analytics.listCompanies());
  }

  @GetMapping("/api/analytics/dashboard")
  public ResponseEntity<?> dashboard(
      @RequestParam String company,
      @RequestParam(defaultValue = "28") int days,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String placement,
      @RequestParam(required = false) String device,
      @RequestParam(required = false) String language) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(
            analytics.dashboard(
                company, clamp(days), AnalyticsService.day(from), AnalyticsService.day(to), placement, device, language));
  }

  @GetMapping("/api/analytics/breakdown")
  public ResponseEntity<?> breakdown(
      @RequestParam String company,
      @RequestParam(defaultValue = "28") int days,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(defaultValue = "placement") String dimension,
      @RequestParam(required = false) String placement,
      @RequestParam(required = false) String device,
      @RequestParam(required = false) String language) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(
            analytics.breakdown(
                company,
                clamp(days),
                AnalyticsService.day(from),
                AnalyticsService.day(to),
                dimension,
                placement,
                device,
                language));
  }

  @GetMapping("/api/analytics/placements")
  public ResponseEntity<?> placementCompare(
      @RequestParam String company,
      @RequestParam(defaultValue = "28") int days,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String campaign,
      @RequestParam(required = false) String placement) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(
            analytics.placementCompare(
                company,
                clamp(days),
                AnalyticsService.day(from),
                AnalyticsService.day(to),
                campaign,
                placement));
  }

  @GetMapping("/api/analytics/activity")
  public ResponseEntity<?> activity(
      @RequestParam String company,
      @RequestParam(defaultValue = "28") int days,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(defaultValue = "all") String kind,
      @RequestParam(defaultValue = "50") int limit) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(
            analytics.activityPage(
                company, clamp(days), AnalyticsService.day(from), AnalyticsService.day(to), kind, limit));
  }

  @GetMapping("/api/analytics/funnel")
  public ResponseEntity<?> funnel(
      @RequestParam String company,
      @RequestParam(defaultValue = "28") int days,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String placement,
      @RequestParam(required = false) String device,
      @RequestParam(required = false) String language) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(
            analytics.funnelPage(
                company, clamp(days), AnalyticsService.day(from), AnalyticsService.day(to), placement, device, language));
  }

  @GetMapping("/api/analytics/journeys")
  public ResponseEntity<?> journeys(
      @RequestParam String company,
      @RequestParam(defaultValue = "28") int days,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String placement,
      @RequestParam(required = false) String device,
      @RequestParam(required = false) String language) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(
            analytics.journeys(
                company, clamp(days), AnalyticsService.day(from), AnalyticsService.day(to), placement, device, language));
  }

  @GetMapping("/api/analytics/results")
  public ResponseEntity<?> results(
      @RequestParam String company,
      @RequestParam(defaultValue = "28") int days,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(analytics.results(company, clamp(days), AnalyticsService.day(from), AnalyticsService.day(to)));
  }

  @GetMapping("/api/analytics/live")
  public ResponseEntity<?> live(@RequestParam String company) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(analytics.live(company));
  }

  @GetMapping("/api/analytics/export")
  public ResponseEntity<byte[]> export(
      @RequestParam String company,
      @RequestParam(defaultValue = "28") int days,
      @RequestParam(defaultValue = "pdf") String format,
      @RequestParam(defaultValue = "all") String sections,
      @RequestParam(required = false) String placement,
      @RequestParam(required = false) String device,
      @RequestParam(required = false) String language,
      @RequestParam(defaultValue = "0") int stars,
      @RequestParam(defaultValue = "any") String reply,
      @RequestParam(defaultValue = "any") String text,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "newest") String sort,
      @RequestParam(defaultValue = "all") String kind,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    try {
      AnalyticsExportService.File file =
          exports.export(
              company,
              clamp(days),
              format,
              sections,
              placement,
              device,
              language,
              stars,
              reply,
              text,
              q,
              sort,
              kind,
              AnalyticsService.day(from),
              AnalyticsService.day(to));
      return ResponseEntity.ok()
          .cacheControl(CacheControl.noStore())
          .contentType(MediaType.parseMediaType(file.mediaType()))
          .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.filename() + "\"")
          .body(file.bytes());
    } catch (UnknownCompanyException ex) {
      return text(404, "Unknown company.");
    } catch (IllegalArgumentException ex) {
      return text(400, ex.getMessage());
    }
  }

  private static ResponseEntity<byte[]> text(int status, String message) {
    return ResponseEntity.status(status)
        .contentType(MediaType.TEXT_PLAIN)
        .body(message.getBytes(StandardCharsets.UTF_8));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<String> badRequest(IllegalArgumentException ex) {
    String message = ex.getMessage() == null ? "Choose a real date range." : ex.getMessage();
    return ResponseEntity.badRequest().contentType(MediaType.TEXT_PLAIN).body(message);
  }

  private static int clamp(int days) {
    return Math.max(1, Math.min(days, 90));
  }
}
