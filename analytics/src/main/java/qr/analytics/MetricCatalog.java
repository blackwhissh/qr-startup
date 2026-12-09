package qr.analytics;

import java.util.List;
import qr.analytics.AnalyticsService.MetricDef;

public final class MetricCatalog {
  private MetricCatalog() {}

  public static List<MetricDef> metrics() {
    return List.of(
        new MetricDef("scans", "Scans", "Page opens. Not a guest and not a review."),
        new MetricDef(
            "visitors",
            "Unique scanners",
            "Distinct visitors who scanned. The same phone or computer counting once."),
        new MetricDef("clicks", "Clicks", "Destination clicks after the page opened."),
        new MetricDef(
            "clickers",
            "Unique clickers",
            "Distinct visitors who clicked at least once."),
        new MetricDef(
            "reviewClicks",
            "Review clicks",
            "Guest-page clicks that open Google. Not a published review."),
        new MetricDef("reviewRate", "Review rate", "Review clicks divided by scans."));
  }
}
