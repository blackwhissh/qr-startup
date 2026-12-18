package qr.analytics;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class AnalyticsExportService {
  static final List<String> SECTIONS =
      List.of(
          "overview",
          "trends",
          "breakdowns",
          "funnel",
          "journeys",
          "results",
          "reviews",
          "live",
          "activity");

  private static final String[] DIMENSIONS = {
    "placement", "device", "language", "target", "hour", "weekday"
  };

  private final AnalyticsService analytics;
  private final ReviewService reviews;

  public AnalyticsExportService(AnalyticsService analytics, ReviewService reviews) {
    this.analytics = analytics;
    this.reviews = reviews;
  }

  public record File(String filename, String mediaType, byte[] bytes) {}

  public File export(
      String slug,
      int days,
      String format,
      String sections,
      String placement,
      String device,
      String language,
      int stars,
      String reply,
      String text,
      String query,
      String sort,
      String kind,
      LocalDate from,
      LocalDate to) {
    String type = format == null ? "" : format.trim().toLowerCase(Locale.ROOT);
    if (!type.equals("pdf") && !type.equals("xlsx")) {
      throw new IllegalArgumentException("Choose PDF or Excel.");
    }
    List<String> chosen = sections(sections);
    var dashboard = analytics.dashboard(slug, days, from, to, placement, device, language);
    days = dashboard.days();
    String subtitle =
        subtitle(dashboard, placement, device, language, stars, reply, text, query, kind);
    List<ReportFiles.Sheet> sheets = new ArrayList<>();
    for (String section : chosen) {
      sheets.add(
          switch (section) {
            case "overview" -> overview(dashboard);
            case "trends" -> trends(dashboard);
            case "breakdowns" -> breakdowns(slug, days, from, to, placement, device, language);
            case "funnel" -> funnel(slug, days, from, to, placement, device, language);
            case "journeys" -> journeys(slug, days, from, to, placement, device, language);
            case "results" -> results(slug, days, from, to);
            case "reviews" -> reviews(slug, days, from, to, stars, reply, text, query, sort);
            case "live" -> live(slug);
            case "activity" -> activity(slug, days, from, to, kind);
            default -> throw new IllegalArgumentException("Unknown section.");
          });
    }
    String title = dashboard.companyName() + " analytics";
    byte[] bytes =
        type.equals("pdf")
            ? ReportFiles.pdf(title, subtitle, sheets)
            : ReportFiles.xlsx(title, subtitle, sheets);
    String media =
        type.equals("pdf")
            ? "application/pdf"
            : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    return new File(filename(slug, chosen, dashboard.to(), type), media, bytes);
  }

  private static List<String> sections(String raw) {
    if (raw == null || raw.isBlank() || raw.trim().equalsIgnoreCase("all")) return SECTIONS;
    Set<String> picked = new LinkedHashSet<>();
    for (String part : raw.split(",")) {
      String id = part.trim().toLowerCase(Locale.ROOT);
      if (id.isEmpty()) continue;
      if (id.equals("all")) return SECTIONS;
      if (!SECTIONS.contains(id)) throw new IllegalArgumentException("Unknown section.");
      picked.add(id);
    }
    if (picked.isEmpty()) throw new IllegalArgumentException("Choose at least one section.");
    return SECTIONS.stream().filter(picked::contains).toList();
  }

  private static String filename(String slug, List<String> chosen, String day, String type) {
    String stem = chosen.size() == 1 ? slug + "-" + chosen.get(0) : slug + "-analytics";
    String date = day == null || day.isBlank() ? LocalDate.now().toString() : day;
    return stem + "-" + date + "." + type;
  }

  private static String subtitle(
      AnalyticsService.DashboardResponse dashboard,
      String placement,
      String device,
      String language,
      int stars,
      String reply,
      String text,
      String query,
      String kind) {
    StringBuilder out = new StringBuilder();
    out.append(dashboard.companyName())
        .append(". ")
        .append(dashboard.from())
        .append(" to ")
        .append(dashboard.to())
        .append(", compared with ")
        .append(dashboard.compareFrom())
        .append(" to ")
        .append(dashboard.compareTo())
        .append(".");
    List<String> filters = new ArrayList<>();
    if (present(placement)) filters.add(label("placement", placement));
    if (present(device)) filters.add(label("device", device));
    if (present(language)) filters.add(language);
    if (!filters.isEmpty()) {
      out.append(" Placement, device, and language filters (")
          .append(String.join(", ", filters))
          .append(") apply to overview, trends, breakdowns, funnel, and journeys.");
    }
    if (stars > 0 || differs(reply, "any") || differs(text, "any") || present(query)) {
      out.append(" Review filters apply to the review list.");
    }
    if (present(kind) && !kind.equalsIgnoreCase("all")) {
      out.append(" Activity is limited to ").append(kind).append(" events.");
    }
    out.append(
        " Activity uses the same company timezone and date range as the dashboard, then lists up to 200 matching events. Live is the current moment and ignores the date range. Review clicks are guest-page opens of Google; published reviews are synced Google reviews and are not assigned to a placement.");
    return out.toString();
  }

  private ReportFiles.Sheet overview(AnalyticsService.DashboardResponse dashboard) {
    List<List<String>> kpis = new ArrayList<>();
    for (AnalyticsService.KpiCard kpi : dashboard.kpis()) {
      kpis.add(
          List.of(
              kpi.label(),
              kpi.percent() ? points(kpi.value()) : count(Math.round(kpi.value())),
              kpi.percent() ? points(kpi.previous()) : count(Math.round(kpi.previous())),
              change(kpi.change()),
              kpi.hint()));
    }
    List<List<String>> days = new ArrayList<>();
    for (AnalyticsService.DayPoint day : dashboard.series()) days.add(dayRow(day));
    List<List<String>> devices = new ArrayList<>();
    for (AnalyticsService.DeviceUnique device : dashboard.byDevice()) {
      devices.add(
          List.of(
              device.label(),
              count(device.scans()),
              count(device.uniqueScanners()),
              change(device.uniqueScannerChange()),
              count(device.clicks()),
              count(device.uniqueClickers()),
              change(device.uniqueClickerChange())));
    }
    AnalyticsService.ReviewGlance glance = dashboard.reviews();
    List<List<String>> glanceRows =
        List.of(
            List.of("Connected", glance.connected() ? "Yes" : "No"),
            List.of("New reviews", count(glance.newReviews())),
            List.of("Average stars", one(glance.averageStars())),
            List.of("Lifetime average", glance.lifetimeAverage() == null ? "-" : one(glance.lifetimeAverage())),
            List.of("Lifetime count", glance.lifetimeCount() == null ? "-" : count(glance.lifetimeCount())));
    return new ReportFiles.Sheet(
        "Overview",
        List.of(
            block(
                "Summary",
                List.of("Metric", "Value", "Previous", "Change", "Note"),
                kpis),
            block(
                "Daily",
                List.of("Date", "Scans", "Unique scanners", "Clicks", "Unique clickers", "Review clicks", "Review rate"),
                days),
            block(
                "Devices",
                List.of(
                    "Device",
                    "Scans",
                    "Unique scanners",
                    "Scanner change",
                    "Clicks",
                    "Unique clickers",
                    "Clicker change"),
                devices),
            named("Top placements", "Share", dashboard.topPlacements()),
            named("Top targets", "Share", dashboard.topTargets()),
            block("Notes", List.of("Note"), dashboard.observations().stream().map(List::of).toList()),
            block("Reviews at a glance", List.of("Metric", "Value"), glanceRows)));
  }

  private ReportFiles.Sheet trends(AnalyticsService.DashboardResponse dashboard) {
    List<AnalyticsService.DayPoint> current = dashboard.series();
    List<AnalyticsService.DayPoint> previous = dashboard.previousSeries();
    List<List<String>> rows = new ArrayList<>();
    int count = Math.max(current.size(), previous.size());
    for (int i = 0; i < count; i++) {
      AnalyticsService.DayPoint now = i < current.size() ? current.get(i) : null;
      AnalyticsService.DayPoint then = i < previous.size() ? previous.get(i) : null;
      rows.add(
          List.of(
              now == null ? "" : now.date(),
              now == null ? "" : count(now.scans()),
              then == null ? "" : count(then.scans()),
              now == null ? "" : count(now.visitors()),
              then == null ? "" : count(then.visitors()),
              now == null ? "" : count(now.clicks()),
              then == null ? "" : count(then.clicks()),
              now == null ? "" : count(now.reviewClicks()),
              then == null ? "" : count(then.reviewClicks()),
              now == null ? "" : ratio(now.reviewRate()),
              then == null ? "" : ratio(then.reviewRate())));
    }
    return new ReportFiles.Sheet(
        "Trends",
        List.of(
            block(
                "Daily, with the previous period beside it",
                List.of(
                    "Date",
                    "Scans",
                    "Previous scans",
                    "Unique scanners",
                    "Previous unique",
                    "Clicks",
                    "Previous clicks",
                    "Review clicks",
                    "Previous review clicks",
                    "Review rate",
                    "Previous review rate"),
                rows)));
  }

  private ReportFiles.Sheet breakdowns(
      String slug, int days, LocalDate from, LocalDate to, String placement, String device, String language) {
    List<ReportFiles.Block> blocks = new ArrayList<>();
    for (String dimension : DIMENSIONS) {
      AnalyticsService.BreakdownResponse response =
          analytics.breakdown(slug, days, from, to, dimension, placement, device, language);
      List<List<String>> rows = new ArrayList<>();
      for (AnalyticsService.BreakdownRow row : response.rows()) {
        rows.add(
            List.of(
                row.label(),
                count(row.scans()),
                count(row.visitors()),
                count(row.clicks()),
                count(row.clickers()),
                ratio(row.clickRate()),
                count(row.reviewClicks()),
                ratio(row.reviewRate()),
                ratio(row.share()),
                change(row.change())));
      }
      blocks.add(
          block(
              titleCase(dimension),
              List.of(
                  "Name",
                  "Scans",
                  "Unique scanners",
                  "Clicks",
                  "Unique clickers",
                  "Click rate",
                  "Review clicks",
                  "Review rate",
                  "Share",
                  "Change"),
              rows));
    }
    return new ReportFiles.Sheet("Breakdowns", blocks);
  }

  private ReportFiles.Sheet funnel(
      String slug, int days, LocalDate from, LocalDate to, String placement, String device, String language) {
    AnalyticsService.FunnelResponse response =
        analytics.funnelPage(slug, days, from, to, placement, device, language);
    List<ReportFiles.Block> blocks = new ArrayList<>();
    blocks.add(funnelBlock("All devices", response.funnel()));
    if (response.byDevice().get("phone") != null) {
      blocks.add(funnelBlock("Phone", response.byDevice().get("phone")));
    }
    if (response.byDevice().get("desk") != null) {
      blocks.add(funnelBlock("Computer", response.byDevice().get("desk")));
    }
    List<List<String>> daysRows = new ArrayList<>();
    for (AnalyticsService.DayPoint day : response.reviewRateSeries()) daysRows.add(dayRow(day));
    blocks.add(
        block(
            "Daily",
            List.of("Date", "Scans", "Unique scanners", "Clicks", "Unique clickers", "Review clicks", "Review rate"),
            daysRows));
    return new ReportFiles.Sheet("Funnel", blocks);
  }

  private ReportFiles.Sheet journeys(
      String slug, int days, LocalDate from, LocalDate to, String placement, String device, String language) {
    AnalyticsService.JourneysResponse response =
        analytics.journeys(slug, days, from, to, placement, device, language);
    return new ReportFiles.Sheet(
        "Journeys",
        List.of(
            block(
                "Scanned visitors",
                List.of("Metric", "Value"),
                List.of(List.of("Scanned visitors", count(response.scannedVisitors())))),
            named("First step after the scan", "Share of visitors", response.firstSteps()),
            named("Most common paths", "Share of visitors", response.paths())));
  }

  private ReportFiles.Sheet results(String slug, int days, LocalDate from, LocalDate to) {
    AnalyticsService.ResultsResponse response = analytics.results(slug, days, from, to);
    List<List<String>> summary =
        List.of(
            List.of("Google connected", response.connected() ? "Yes" : "No"),
            List.of("Review clicks", count(response.reviewClicks())),
            List.of("Previous review clicks", count(response.previousReviewClicks())),
            List.of(
                "Review click change",
                change(changeRatio(response.reviewClicks(), response.previousReviewClicks()))),
            List.of("Published reviews", count(response.published())),
            List.of("Previous published reviews", count(response.previousPublished())),
            List.of(
                "Published change",
                change(changeRatio(response.published(), response.previousPublished()))),
            List.of("Published per 100 clicks", one(response.publishedPerHundred())),
            List.of("Published on the same calendar day", count(response.sameCalendarDay())));
    List<List<String>> series = new ArrayList<>();
    for (AnalyticsService.ResultDay day : response.series()) {
      series.add(List.of(day.date(), count(day.reviewClicks()), count(day.published())));
    }
    List<List<String>> placements = new ArrayList<>();
    for (AnalyticsService.PlacementResult row : response.placements()) {
      placements.add(List.of(row.label(), count(row.reviewClicks())));
    }
    return new ReportFiles.Sheet(
        "Results",
        List.of(
            block("Summary", List.of("Metric", "Value"), summary),
            block("Daily", List.of("Date", "Review clicks", "Published reviews"), series),
            block("Review clicks by placement", List.of("Placement", "Review clicks"), placements),
            block(
                "Note",
                List.of("Note"),
                List.of(
                    List.of(
                        "Published Google reviews are counted for the location only. They are not assigned to a placement.")))));
  }

  private ReportFiles.Sheet reviews(
      String slug,
      int days,
      LocalDate from,
      LocalDate to,
      int stars,
      String reply,
      String text,
      String query,
      String sort) {
    ReviewService.ReviewPage page = reviews.page(slug, days, from, to, stars, reply, text, query, sort);
    if (!page.connected()) {
      return new ReportFiles.Sheet(
          "Reviews",
          List.of(block("Reviews", List.of("Note"), List.of(List.of(page.message() == null ? "" : page.message())))));
    }
    List<List<String>> summary = new ArrayList<>();
    summary.add(List.of("New reviews", count(page.newReviews())));
    summary.add(List.of("Average stars", one(page.averageStars())));
    summary.add(List.of("Needs a reply", count(page.needsReply())));
    summary.add(List.of("Median reply hours", page.medianReplyHours() == null ? "-" : one(page.medianReplyHours())));
    summary.add(List.of("Replied within an hour", count(page.underHour())));
    summary.add(List.of("Replied the same day", count(page.sameDay())));
    summary.add(List.of("Replied later", count(page.later())));
    summary.add(List.of("Lifetime average", page.lifetimeAverage() == null ? "-" : one(page.lifetimeAverage())));
    summary.add(List.of("Lifetime count", page.lifetimeCount() == null ? "-" : count(page.lifetimeCount())));
    int[] distribution = page.starDistribution();
    for (int star = 5; star >= 1; star--) {
      int value = distribution != null && distribution.length >= star ? distribution[star - 1] : 0;
      summary.add(List.of(star + " star", count(value)));
    }
    List<List<String>> series = new ArrayList<>();
    for (ReviewService.DayCount day : page.series()) {
      series.add(List.of(day.date(), count(day.value())));
    }
    List<List<String>> items = new ArrayList<>();
    for (ReviewService.ReviewItem item : page.items()) {
      items.add(
          List.of(
              item.createdLabel(),
              item.reviewerName() == null ? "" : item.reviewerName(),
              count(item.stars()),
              item.comment() == null ? "" : item.comment(),
              item.replied() ? "Yes" : "No",
              item.replyText() == null ? "" : item.replyText(),
              item.source() == null ? "" : item.source()));
    }
    return new ReportFiles.Sheet(
        "Reviews",
        List.of(
            block("Summary", List.of("Metric", "Value"), summary),
            block("New reviews by day", List.of("Date", "Reviews"), series),
            block(
                "Reviews",
                List.of("Date", "Reviewer", "Stars", "Comment", "Replied", "Reply", "Source"),
                items)));
  }

  private ReportFiles.Sheet live(String slug) {
    AnalyticsService.LiveResponse response = analytics.live(slug);
    List<List<String>> summary =
        List.of(
            List.of("On the page now", count(response.onPageNow())),
            List.of("Opens in the last 30 minutes", count(response.opens30m())),
            List.of("Review clicks in the last 30 minutes", count(response.reviewClicks30m())),
            List.of("Other clicks in the last 30 minutes", count(response.otherClicks30m())));
    List<List<String>> people = new ArrayList<>();
    for (AnalyticsService.LivePerson person : response.people()) {
      people.add(List.of(person.seen(), person.placement(), person.device(), person.lastAction()));
    }
    return new ReportFiles.Sheet(
        "Live",
        List.of(
            block("Right now", List.of("Metric", "Value"), summary),
            named("Opens in the last 30 minutes", "Share", response.opens()),
            block("People", List.of("Seen", "Placement", "Device", "Last action"), people)));
  }

  private ReportFiles.Sheet activity(
      String slug, int days, LocalDate from, LocalDate to, String kind) {
    AnalyticsService.ActivityResponse response =
        analytics.activityPage(slug, days, from, to, kind, 200);
    List<List<String>> rows = new ArrayList<>();
    for (AnalyticsService.ActivityItem item : response.items()) {
      rows.add(
          List.of(
              item.atLabel(),
              titleCase(item.kind()),
              item.placementLabel(),
              item.targetLabel(),
              item.deviceLabel(),
              item.language()));
    }
    String heading =
        "Events from "
            + response.from()
            + " to "
            + response.to()
            + " ("
            + response.timezone()
            + ")";
    return new ReportFiles.Sheet(
        "Activity",
        List.of(
            block(
                heading,
                List.of("Time", "Event", "Placement", "Target", "Device", "Language"),
                rows)));
  }

  private static ReportFiles.Block funnelBlock(String title, AnalyticsService.Funnel funnel) {
    List<List<String>> rows = new ArrayList<>();
    for (AnalyticsService.FunnelStep step : List.of(funnel.scan(), funnel.click(), funnel.review())) {
      rows.add(List.of(step.label(), count(step.count()), ratio(step.ofFirst()), ratio(step.ofPrevious())));
    }
    return block(title, List.of("Step", "Count", "Share of scans", "Share of previous step"), rows);
  }

  private static ReportFiles.Block named(String title, String shareHeader, List<AnalyticsService.NamedCount> rows) {
    List<List<String>> body = new ArrayList<>();
    for (AnalyticsService.NamedCount row : rows) {
      body.add(List.of(row.label(), count(row.value()), ratio(row.share())));
    }
    return block(title, List.of("Name", "Count", shareHeader), body);
  }

  private static List<String> dayRow(AnalyticsService.DayPoint day) {
    return List.of(
        day.date(),
        count(day.scans()),
        count(day.visitors()),
        count(day.clicks()),
        count(day.clickers()),
        count(day.reviewClicks()),
        ratio(day.reviewRate()));
  }

  private static ReportFiles.Block block(String title, List<String> headers, List<List<String>> rows) {
    return new ReportFiles.Block(title, headers, rows);
  }

  private static double changeRatio(long current, long previous) {
    if (previous == 0) return current == 0 ? 0 : 1;
    return (current - previous) / (double) previous;
  }

  private static String count(long value) {
    return Long.toString(value);
  }

  private static String one(double value) {
    return String.format(Locale.US, "%.1f", value);
  }

  private static String points(double value) {
    double rounded = Math.round(value * 10) / 10.0;
    if (Math.abs(rounded - Math.rint(rounded)) < 0.001) return Math.round(rounded) + "%";
    return String.format(Locale.US, "%.1f%%", rounded);
  }

  private static String ratio(double value) {
    return points(value * 100);
  }

  private static String change(double value) {
    if (Double.isNaN(value)) return "-";
    if (value == 1d) return "New";
    long pct = Math.round(value * 100);
    if (pct == 0) return "0%";
    return (pct > 0 ? "+" : "") + pct + "%";
  }

  private static boolean present(String value) {
    return value != null && !value.isBlank();
  }

  private static boolean differs(String value, String expected) {
    return value != null && !value.isBlank() && !value.equalsIgnoreCase(expected);
  }

  private static String titleCase(String value) {
    if (value == null || value.isBlank()) return "";
    return value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1);
  }

  private static String label(String dimension, String key) {
    if ("placement".equals(dimension)) {
      return switch (key) {
        case "menu" -> "Table card";
        case "review" -> "Receipt";
        default -> key;
      };
    }
    return switch (key) {
      case "phone" -> "Phone";
      case "desk" -> "Computer";
      default -> key;
    };
  }
}
