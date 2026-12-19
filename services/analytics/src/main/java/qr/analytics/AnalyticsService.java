package qr.analytics;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import qr.analytics.EventStore.EventRow;

@Service
public class AnalyticsService {
  private static final DateTimeFormatter DAY_LABEL =
      DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
  private static final DateTimeFormatter CLOCK =
      DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH);

  private final CompanyRepository companies;
  private final EventStore events;
  private final ReviewStore reviews;

  public AnalyticsService(CompanyRepository companies, EventStore events, ReviewStore reviews) {
    this.companies = companies;
    this.events = events;
    this.reviews = reviews;
  }

  public List<CompanySummary> listCompanies() {
    return companies.list().stream()
        .map(
            company ->
                new CompanySummary(
                    company.slug(),
                    company.name(),
                    company.category(),
                    company.timezone(),
                    company.googleConnected()))
        .toList();
  }

  public DashboardResponse dashboard(String slug, int days, String placement, String device, String language) {
    return dashboard(slug, days, null, null, placement, device, language);
  }

  public DashboardResponse dashboard(
      String slug,
      int days,
      LocalDate from,
      LocalDate to,
      String placement,
      String device,
      String language) {
    Company company = requireCompany(slug);
    ZoneId zone = ZoneId.of(company.timezone());
    Window current = window(days, zone, from, to);
    days = current.days();
    Window previous = previousWindow(current, zone);
    List<EventRow> currentRows = filter(events.load(company.id(), current.from, current.to), placement, device, language);
    List<EventRow> previousRows =
        filter(events.load(company.id(), previous.from, previous.to), placement, device, language);

    Totals totals = totals(currentRows);
    Totals previousTotals = totals(previousRows);
    List<DayPoint> series = daySeries(currentRows, current.startDay, days, zone);
    List<DayPoint> previousSeries = daySeries(previousRows, previous.startDay, days, zone);
    Funnel funnel = funnel(currentRows);
    List<NamedCount> topPlacements = top(currentRows, true, "placement", 8);
    List<NamedCount> topTargets = top(currentRows, false, "target", 8);
    List<DeviceUnique> byDevice = deviceUniques(currentRows, previousRows);
    List<String> observations = observations(totals, previousTotals, currentRows, funnel);
    List<ActivityItem> recent = activity(company, current, 12, null);
    ReviewGlance reviewGlance = reviewGlance(company, current.from, current.to);

    return new DashboardResponse(
        company.slug(),
        company.name(),
        days,
        current.startDay.toString(),
        current.endDay.toString(),
        previous.startDay.toString(),
        previous.endDay.toString(),
        MetricCatalog.metrics(),
        kpiCards(totals, previousTotals, series),
        series,
        previousSeries,
        funnel,
        topPlacements,
        topTargets,
        byDevice,
        observations,
        recent,
        reviewGlance);
  }

  public BreakdownResponse breakdown(
      String slug, int days, String dimension, String placement, String device, String language) {
    return breakdown(slug, days, null, null, dimension, placement, device, language);
  }

  public BreakdownResponse breakdown(
      String slug,
      int days,
      LocalDate from,
      LocalDate to,
      String dimension,
      String placement,
      String device,
      String language) {
    Company company = requireCompany(slug);
    ZoneId zone = ZoneId.of(company.timezone());
    Window current = window(days, zone, from, to);
    days = current.days();
    Window previous = previousWindow(current, zone);
    List<EventRow> currentRows = filter(events.load(company.id(), current.from, current.to), placement, device, language);
    List<EventRow> previousRows =
        filter(events.load(company.id(), previous.from, previous.to), placement, device, language);
    String dim = dimension == null ? "placement" : dimension.toLowerCase(Locale.ROOT);
    Map<String, Totals> currentMap = group(currentRows, dim, zone);
    Map<String, Totals> previousMap = group(previousRows, dim, zone);
    long totalScans = currentMap.values().stream().mapToLong(Totals::scans).sum();
    long totalClicks = currentMap.values().stream().mapToLong(Totals::clicks).sum();
    List<BreakdownRow> rows = new ArrayList<>();
    Set<String> keys = new HashSet<>();
    keys.addAll(currentMap.keySet());
    keys.addAll(previousMap.keySet());
    for (String key : keys) {
      Totals now = currentMap.getOrDefault(key, Totals.EMPTY);
      Totals then = previousMap.getOrDefault(key, Totals.EMPTY);
      long shareBase = now.scans > 0 ? totalScans : totalClicks;
      long shareValue = now.scans > 0 ? now.scans : now.clicks;
      rows.add(
          new BreakdownRow(
              key,
              labelFor(dim, key),
              now.scans,
              now.visitors,
              now.clicks,
              now.clickers,
              rate(now.clicks, now.scans),
              now.reviewClicks,
              rate(now.reviewClicks, now.scans),
              shareBase == 0 ? 0 : (double) shareValue / shareBase,
              change(now.scans > 0 ? now.scans : now.clicks, then.scans > 0 ? then.scans : then.clicks)));
    }
    rows.sort(Comparator.comparingLong((BreakdownRow row) -> Math.max(row.scans(), row.clicks())).reversed());
    return new BreakdownResponse(company.slug(), days, dim, rows);
  }

  public ActivityResponse activityPage(String slug, String kind, int limit) {
    return activityPage(slug, 28, null, null, kind, limit);
  }

  public ActivityResponse activityPage(
      String slug, int days, LocalDate from, LocalDate to, String kind, int limit) {
    Company company = requireCompany(slug);
    ZoneId zone = ZoneId.of(company.timezone());
    Window current = window(days, zone, from, to);
    List<ActivityItem> items = activity(company, current, Math.min(Math.max(limit, 1), 200), kind);
    return new ActivityResponse(
        company.slug(),
        current.days(),
        current.startDay.toString(),
        current.endDay.toString(),
        company.timezone(),
        items);
  }

  public FunnelResponse funnelPage(String slug, int days, String placement, String device, String language) {
    return funnelPage(slug, days, null, null, placement, device, language);
  }

  public FunnelResponse funnelPage(
      String slug, int days, LocalDate from, LocalDate to, String placement, String device, String language) {
    Company company = requireCompany(slug);
    ZoneId zone = ZoneId.of(company.timezone());
    Window current = window(days, zone, from, to);
    days = current.days();
    List<EventRow> rows = filter(events.load(company.id(), current.from, current.to), placement, device, language);
    Funnel funnel = funnel(rows);
    Map<String, Funnel> byDevice = new LinkedHashMap<>();
    byDevice.put("phone", funnel(rows.stream().filter(row -> "phone".equals(row.device())).toList()));
    byDevice.put("desk", funnel(rows.stream().filter(row -> "desk".equals(row.device())).toList()));
    List<DayPoint> conversion = daySeries(rows, current.startDay, days, zone);
    return new FunnelResponse(company.slug(), days, funnel, byDevice, conversion);
  }

  public JourneysResponse journeys(String slug, int days, String placement, String device, String language) {
    return journeys(slug, days, null, null, placement, device, language);
  }

  public JourneysResponse journeys(
      String slug, int days, LocalDate from, LocalDate to, String placement, String device, String language) {
    Company company = requireCompany(slug);
    ZoneId zone = ZoneId.of(company.timezone());
    Window current = window(days, zone, from, to);
    days = current.days();
    List<EventRow> rows = filter(events.load(company.id(), current.from, current.to), placement, device, language);
    Map<String, List<EventRow>> byActor =
        rows.stream().collect(Collectors.groupingBy(EventRow::actor));
    Map<String, Long> firstStep = new LinkedHashMap<>();
    Map<String, Long> paths = new LinkedHashMap<>();
    long scanned = 0;
    for (List<EventRow> actorRows : byActor.values()) {
      List<EventRow> ordered =
          actorRows.stream().sorted(Comparator.comparing(EventRow::at)).toList();
      EventRow firstScan =
          ordered.stream().filter(row -> "scan".equals(row.name())).findFirst().orElse(null);
      if (firstScan == null) continue;
      scanned += 1;
      List<String> clickTargets =
          ordered.stream()
              .filter(row -> row.at().isAfter(firstScan.at()) || row.at().equals(firstScan.at()))
              .filter(row -> "click".equals(row.name()))
              .map(row -> row.target() == null || row.target().isBlank() ? "link" : row.target())
              .toList();
      if (clickTargets.isEmpty()) {
        firstStep.merge("left", 1L, Long::sum);
        paths.merge("Scan, then leave", 1L, Long::sum);
      } else {
        String first = clickTargets.get(0);
        firstStep.merge(first, 1L, Long::sum);
        if (clickTargets.size() == 1) {
          paths.merge("Scan → " + labelFor("target", first), 1L, Long::sum);
        } else {
          paths.merge(
              "Scan → " + labelFor("target", first) + " → " + labelFor("target", clickTargets.get(1)),
              1L,
              Long::sum);
        }
      }
    }
    long finalScanned = scanned;
    List<NamedCount> first =
        firstStep.entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .map(
                entry ->
                    new NamedCount(
                        entry.getKey(),
                        labelFor("target", entry.getKey().equals("left") ? "left" : entry.getKey()),
                        entry.getValue(),
                        finalScanned == 0 ? 0 : (double) entry.getValue() / finalScanned))
            .toList();
    List<NamedCount> pathRows =
        paths.entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .limit(8)
            .map(
                entry ->
                    new NamedCount(
                        entry.getKey(),
                        entry.getKey(),
                        entry.getValue(),
                        finalScanned == 0 ? 0 : (double) entry.getValue() / finalScanned))
            .toList();
    return new JourneysResponse(company.slug(), days, scanned, first, pathRows);
  }

  public ResultsResponse results(String slug, int days) {
    return results(slug, days, null, null);
  }

  public ResultsResponse results(String slug, int days, LocalDate from, LocalDate to) {
    Company company = requireCompany(slug);
    ZoneId zone = ZoneId.of(company.timezone());
    Window current = window(days, zone, from, to);
    days = current.days();
    Window previous = previousWindow(current, zone);
    List<EventRow> currentRows = events.load(company.id(), current.from, current.to);
    List<EventRow> previousRows = events.load(company.id(), previous.from, previous.to);
    long reviewClicks = currentRows.stream().filter(AnalyticsService::isReviewClick).count();
    long previousReviewClicks = previousRows.stream().filter(AnalyticsService::isReviewClick).count();
    List<ReviewStore.ReviewRow> currentReviews = reviews.list(company.id(), current.from, current.to, 0, "any", "any", "", "newest");
    List<ReviewStore.ReviewRow> previousReviews =
        reviews.list(company.id(), previous.from, previous.to, 0, "any", "any", "", "newest");
    long published = currentReviews.size();
    long previousPublished = previousReviews.size();
    Set<LocalDate> clickDays =
        currentRows.stream()
            .filter(AnalyticsService::isReviewClick)
            .map(row -> LocalDate.ofInstant(row.at(), zone))
            .collect(Collectors.toSet());
    long sameDay =
        currentReviews.stream()
            .filter(row -> clickDays.contains(LocalDate.ofInstant(Instant.ofEpochMilli(row.createdAt()), zone)))
            .count();
    Map<LocalDate, long[]> byDay = new LinkedHashMap<>();
    for (int i = 0; i < days; i += 1) {
      byDay.put(current.startDay.plusDays(i), new long[] {0, 0});
    }
    for (EventRow row : currentRows) {
      if (!isReviewClick(row)) continue;
      LocalDate day = LocalDate.ofInstant(row.at(), zone);
      long[] bucket = byDay.get(day);
      if (bucket != null) bucket[0] += 1;
    }
    for (ReviewStore.ReviewRow row : currentReviews) {
      LocalDate day = LocalDate.ofInstant(Instant.ofEpochMilli(row.createdAt()), zone);
      long[] bucket = byDay.get(day);
      if (bucket != null) bucket[1] += 1;
    }
    List<ResultDay> series =
        byDay.entrySet().stream()
            .map(
                entry ->
                    new ResultDay(
                        DAY_LABEL.format(entry.getKey()),
                        entry.getKey().toString(),
                        entry.getValue()[0],
                        entry.getValue()[1]))
            .toList();
    // Observed review clicks only. Synced Google reviews have no placement — do not infer one.
    Map<String, Long> clickByPlacement = new LinkedHashMap<>();
    clickByPlacement.put("menu", 0L);
    clickByPlacement.put("review", 0L);
    for (EventRow row : currentRows) {
      if (!isReviewClick(row)) continue;
      clickByPlacement.merge(row.placement() == null || row.placement().isBlank() ? "—" : row.placement(), 1L, Long::sum);
    }
    List<PlacementResult> placements = new ArrayList<>();
    for (Map.Entry<String, Long> entry : clickByPlacement.entrySet()) {
      placements.add(
          new PlacementResult(entry.getKey(), labelFor("placement", entry.getKey()), entry.getValue()));
    }
    return new ResultsResponse(
        company.slug(),
        company.timezone(),
        days,
        current.startDay.toString(),
        current.endDay.toString(),
        company.googleConnected(),
        reviewClicks,
        previousReviewClicks,
        published,
        previousPublished,
        reviewClicks == 0 ? 0 : published * 100.0 / reviewClicks,
        sameDay,
        series,
        placements);
  }

  public LiveResponse live(String slug) {
    Company company = requireCompany(slug);
    long now = System.currentTimeMillis();
    long fiveMinutes = now - 5 * 60_000L;
    long thirtyMinutes = now - 30 * 60_000L;
    List<EventRow> rows = events.loadSince(company.id(), thirtyMinutes);
    Map<String, EventRow> latestByActor = new LinkedHashMap<>();
    for (EventRow row : rows) {
      latestByActor.putIfAbsent(row.actor(), row);
    }
    List<LivePerson> people =
        latestByActor.values().stream()
            .filter(row -> row.at().toEpochMilli() >= fiveMinutes)
            .sorted(Comparator.comparing(EventRow::at).reversed())
            .limit(20)
            .map(
                row ->
                    new LivePerson(
                        relative(row.at().toEpochMilli(), now),
                        labelFor("placement", row.placement()),
                        labelFor("device", row.device()),
                        "scan".equals(row.name())
                            ? "Reading the page"
                            : "Opened " + labelFor("target", row.target())))
            .toList();
    long[] buckets = new long[15];
    for (EventRow row : rows) {
      if (!"scan".equals(row.name())) continue;
      int index = (int) ((now - row.at().toEpochMilli()) / 120_000L);
      if (index >= 0 && index < buckets.length) buckets[buckets.length - 1 - index] += 1;
    }
    List<NamedCount> opens = new ArrayList<>();
    for (int i = 0; i < buckets.length; i += 1) {
      opens.add(new NamedCount(String.valueOf(30 - i * 2) + "m", String.valueOf(30 - i * 2) + "m", buckets[i], 0));
    }
    long opens30 = rows.stream().filter(row -> "scan".equals(row.name())).count();
    long reviewClicks = rows.stream().filter(AnalyticsService::isReviewClick).count();
    long otherClicks =
        rows.stream().filter(row -> "click".equals(row.name()) && !isReviewClick(row)).count();
    return new LiveResponse(company.slug(), people.size(), opens30, reviewClicks, otherClicks, opens, people);
  }

  private ReviewGlance reviewGlance(Company company, long from, long to) {
    if (!company.googleConnected()) {
      return new ReviewGlance(false, 0, 0, null, null);
    }
    List<ReviewStore.ReviewRow> rows = reviews.list(company.id(), from, to, 0, "any", "any", "", "newest");
    double average =
        rows.isEmpty()
            ? 0
            : rows.stream().mapToInt(ReviewStore.ReviewRow::stars).average().orElse(0);
    return new ReviewGlance(
        true,
        rows.size(),
        average,
        company.googleAverageRating(),
        company.googleTotalReviewCount());
  }

  private List<ActivityItem> activity(Company company, Window window, int limit, String kind) {
    ZoneId zone = ZoneId.of(company.timezone());
    return events.recent(company.id(), window.from, window.to, kind, limit).stream()
        .map(
            row ->
                new ActivityItem(
                    CLOCK.format(Instant.ofEpochMilli(row.at()).atZone(zone)),
                    row.at(),
                    row.name(),
                    "unknown".equals(row.placementState()) ? "Unknown" : labelFor("placement", row.placement()),
                    row.placement(),
                    "scan".equals(row.name()) ? "Scan" : labelFor("target", row.target()),
                    row.target(),
                    labelFor("device", row.device()),
                    row.device(),
                    row.language() == null || row.language().isBlank() ? "—" : row.language()))
        .toList();
  }

  /**
   * QR-38: opens are scans, actions are clicks, and the action rate uses opens as the denominator.
   * A placement with zero opens has no rate. A click is never a purchase or a posted review.
   */
  public Map<String, Object> placementCompare(
      String slug, int days, LocalDate from, LocalDate to, String campaign, String placement) {
    Company company = requireCompany(slug);
    ZoneId zone = ZoneId.of(company.timezone());
    Window current = window(days, zone, from, to);
    String campaignFilter = campaign == null ? "" : campaign.trim();
    String placementFilter = placement == null ? "" : placement.trim();
    Map<String, int[]> counts = new LinkedHashMap<>();
    Map<String, EventStore.AttributedEvent> samples = new LinkedHashMap<>();
    int raw = 0;
    for (EventStore.AttributedEvent event : events.loadAttributed(company.id(), current.from(), current.to())) {
      if (!campaignFilter.isEmpty() && !campaignFilter.equals(nullToEmpty(event.campaign()))) continue;
      if (!matchesPlacement(event, placementFilter)) continue;
      raw++;
      String key = compareKey(event);
      samples.putIfAbsent(key, event);
      int[] pair = counts.computeIfAbsent(key, ignored -> new int[2]);
      if ("scan".equals(event.name())) pair[0]++;
      else if ("click".equals(event.name())) pair[1]++;
    }
    List<Map<String, Object>> rows = new ArrayList<>();
    int opens = 0;
    int actions = 0;
    for (Map.Entry<String, int[]> entry : counts.entrySet()) {
      EventStore.AttributedEvent sample = samples.get(entry.getKey());
      int rowOpens = entry.getValue()[0];
      int rowActions = entry.getValue()[1];
      opens += rowOpens;
      actions += rowActions;
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("key", entry.getKey());
      row.put("placementId", nullToEmpty(sample.placementId()));
      row.put("label", compareLabel(sample));
      row.put("campaign", nullToEmpty(sample.campaign()));
      row.put("state", nullToEmpty(sample.state()).isEmpty() ? "legacy" : sample.state());
      row.put("revision", sample.revision());
      row.put("opens", rowOpens);
      row.put("actions", rowActions);
      row.put("actionRate", rowOpens == 0 ? null : (double) rowActions / rowOpens);
      rows.add(row);
    }
    rows.sort(Comparator.comparing((Map<String, Object> row) -> String.valueOf(row.get("label"))));
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("company", company.slug());
    body.put("companyName", company.name());
    body.put("days", current.days());
    body.put("from", current.startDay().toString());
    body.put("to", current.endDay().toString());
    body.put("opens", opens);
    body.put("actions", actions);
    body.put("actionRate", opens == 0 ? null : (double) actions / opens);
    body.put("rawEvents", raw);
    body.put("rows", rows);
    body.put(
        "definitions",
        Map.of(
            "opens", "Page scans in this period. Not a guest.",
            "actions", "Clicks in this period. Not a purchase and not a posted review.",
            "actionRate", "Actions divided by opens. No rate when opens are zero."));
    return body;
  }

  private static boolean matchesPlacement(EventStore.AttributedEvent event, String filter) {
    if (filter.isEmpty()) return true;
    String state = nullToEmpty(event.state());
    if ("unknown".equals(filter)) return "unknown".equals(state);
    if ("legacy".equals(filter)) return state.isEmpty() || "legacy".equals(state);
    return filter.equals(nullToEmpty(event.placementId()));
  }

  private static String compareKey(EventStore.AttributedEvent event) {
    String state = nullToEmpty(event.state()).isEmpty() ? "legacy" : event.state();
    if ("legacy".equals(state)) return "legacy:" + nullToEmpty(event.entry());
    if ("unknown".equals(state)) return "unknown:" + nullToEmpty(event.placementId());
    return "known:" + nullToEmpty(event.placementId()) + ":" + event.revision();
  }

  private static String compareLabel(EventStore.AttributedEvent event) {
    String state = nullToEmpty(event.state());
    if (state.isEmpty() || "legacy".equals(state)) {
      return "review".equals(event.entry()) ? "Legacy receipt" : "Legacy table card";
    }
    if ("unknown".equals(state)) return "Unknown";
    String label = nullToEmpty(event.label());
    return label.isEmpty() ? nullToEmpty(event.placementId()) : label;
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }

  private Company requireCompany(String slug) {
    return companies
        .findBySlug(slug)
        .orElseThrow(() -> new UnknownCompanyException(slug));
  }

  private static List<EventRow> filter(
      List<EventRow> rows, String placement, String device, String language) {
    return rows.stream()
        .filter(row -> placement == null || placement.isBlank() || placement.equals(row.placement()))
        .filter(row -> device == null || device.isBlank() || device.equals(row.device()))
        .filter(
            row ->
                language == null
                    || language.isBlank()
                    || language.equals(row.language()))
        .toList();
  }

  private static Totals totals(List<EventRow> rows) {
    long scans = 0;
    long clicks = 0;
    long reviewClicks = 0;
    Set<String> visitors = new HashSet<>();
    Set<String> clickers = new HashSet<>();
    for (EventRow row : rows) {
      if ("scan".equals(row.name())) {
        scans += 1;
        visitors.add(row.actor());
      } else if ("click".equals(row.name())) {
        clicks += 1;
        clickers.add(row.actor());
        if (isReviewClick(row)) reviewClicks += 1;
      }
    }
    return new Totals(scans, visitors.size(), clicks, clickers.size(), reviewClicks);
  }

  private static List<DeviceUnique> deviceUniques(List<EventRow> currentRows, List<EventRow> previousRows) {
    Map<String, Totals> current = group(currentRows, "device", ZoneId.of("UTC"));
    Map<String, Totals> previous = group(previousRows, "device", ZoneId.of("UTC"));
    List<DeviceUnique> rows = new ArrayList<>();
    for (String key : List.of("phone", "desk")) {
      Totals now = current.getOrDefault(key, Totals.EMPTY);
      Totals then = previous.getOrDefault(key, Totals.EMPTY);
      rows.add(
          new DeviceUnique(
              key,
              labelFor("device", key),
              now.scans,
              now.visitors,
              now.clicks,
              now.clickers,
              change(now.visitors, then.visitors),
              change(now.clickers, then.clickers)));
    }
    return rows;
  }

  private static Funnel funnel(List<EventRow> rows) {
    Map<String, List<EventRow>> byActor =
        rows.stream().collect(Collectors.groupingBy(EventRow::actor));
    long scanned = 0;
    long clicked = 0;
    long reviewed = 0;
    for (List<EventRow> actorRows : byActor.values()) {
      boolean hasScan = actorRows.stream().anyMatch(row -> "scan".equals(row.name()));
      if (!hasScan) continue;
      scanned += 1;
      boolean hasClick = actorRows.stream().anyMatch(row -> "click".equals(row.name()));
      if (hasClick) clicked += 1;
      boolean hasReview = actorRows.stream().anyMatch(AnalyticsService::isReviewClick);
      if (hasReview) reviewed += 1;
    }
    return new Funnel(
        new FunnelStep("scan", "Scan", scanned, 1, 1),
        new FunnelStep("click", "Any click", clicked, rate(clicked, scanned), scanned == 0 ? 0 : (double) clicked / scanned),
        new FunnelStep(
            "review",
            "Review click",
            reviewed,
            rate(reviewed, scanned),
            clicked == 0 ? 0 : (double) reviewed / clicked));
  }

  private static List<DayPoint> daySeries(
      List<EventRow> rows, LocalDate startDay, int days, ZoneId zone) {
    Map<LocalDate, MutableDay> byDay = new LinkedHashMap<>();
    for (int i = 0; i < days; i += 1) {
      LocalDate day = startDay.plusDays(i);
      byDay.put(day, new MutableDay(day));
    }
    for (EventRow row : rows) {
      LocalDate day = LocalDate.ofInstant(row.at(), zone);
      MutableDay bucket = byDay.get(day);
      if (bucket == null) continue;
      if ("scan".equals(row.name())) {
        bucket.scans += 1;
        bucket.visitors.add(row.actor());
      } else if ("click".equals(row.name())) {
        bucket.clicks += 1;
        bucket.clickers.add(row.actor());
        if (isReviewClick(row)) bucket.reviewClicks += 1;
      }
    }
    return byDay.values().stream().map(MutableDay::freeze).toList();
  }

  private static Map<String, Totals> group(List<EventRow> rows, String dimension, ZoneId zone) {
    Map<String, List<EventRow>> groups = new HashMap<>();
    for (EventRow row : rows) {
      String key =
          switch (dimension) {
            case "target" -> {
              if (!"click".equals(row.name())) yield null;
              yield row.target() == null || row.target().isBlank() ? "link" : row.target();
            }
            case "device" -> row.device();
            case "language" -> row.language() == null || row.language().isBlank() ? "—" : row.language();
            case "hour" -> String.format("%02d:00", ZonedDateTime.ofInstant(row.at(), zone).getHour());
            case "weekday" -> DayOfWeek.from(LocalDate.ofInstant(row.at(), zone)).name().substring(0, 3);
            default -> row.placement();
          };
      if (key == null) continue;
      groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(row);
    }
    Map<String, Totals> out = new LinkedHashMap<>();
    for (Map.Entry<String, List<EventRow>> entry : groups.entrySet()) {
      out.put(entry.getKey(), totals(entry.getValue()));
    }
    return out;
  }

  private static List<NamedCount> top(List<EventRow> rows, boolean placements, String ignored, int limit) {
    Map<String, Long> counts = new HashMap<>();
    for (EventRow row : rows) {
      if (placements) {
        if (!"scan".equals(row.name())) continue;
        counts.merge(row.placement(), 1L, Long::sum);
      } else {
        if (!"click".equals(row.name())) continue;
        String target = row.target() == null || row.target().isBlank() ? "link" : row.target();
        counts.merge(target, 1L, Long::sum);
      }
    }
    long total = counts.values().stream().mapToLong(Long::longValue).sum();
    return counts.entrySet().stream()
        .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
        .limit(limit)
        .map(
            entry ->
                new NamedCount(
                    entry.getKey(),
                    labelFor(placements ? "placement" : "target", entry.getKey()),
                    entry.getValue(),
                    total == 0 ? 0 : (double) entry.getValue() / total))
        .toList();
  }

  private static List<KpiCard> kpiCards(Totals now, Totals then, List<DayPoint> series) {
    return List.of(
        kpi("scans", "Scans", now.scans, then.scans, false, series.stream().mapToDouble(DayPoint::scans).toArray(), "Page opens. Not a guest and not a review."),
        kpi("visitors", "Unique scanners", now.visitors, then.visitors, false, series.stream().mapToDouble(DayPoint::visitors).toArray(), "Distinct visitors who scanned. The same phone or computer counting once."),
        kpi("clicks", "Clicks", now.clicks, then.clicks, false, series.stream().mapToDouble(DayPoint::clicks).toArray(), "Destination clicks after the page opened."),
        kpi("clickers", "Unique clickers", now.clickers, then.clickers, false, series.stream().mapToDouble(DayPoint::clickers).toArray(), "Distinct visitors who clicked at least once."),
        kpi("reviewClicks", "Review clicks", now.reviewClicks, then.reviewClicks, false, series.stream().mapToDouble(DayPoint::reviewClicks).toArray(), "Guest-page clicks that open Google. Not a published review."),
        kpi("reviewRate", "Review rate", rate(now.reviewClicks, now.scans) * 100, rate(then.reviewClicks, then.scans) * 100, true, series.stream().mapToDouble(point -> rate(point.reviewClicks(), point.scans()) * 100).toArray(), "Review clicks divided by scans."));
  }

  private static KpiCard kpi(
      String id, String label, double current, double previous, boolean percent, double[] spark, String hint) {
    return new KpiCard(id, label, current, previous, change(current, previous), percent, spark, hint);
  }

  private static List<String> observations(Totals now, Totals then, List<EventRow> rows, Funnel funnel) {
    List<String> lines = new ArrayList<>();
    if (now.scans == 0) {
      lines.add("No events were recorded in this range. Open a table card or receipt to record the first scan.");
      return lines;
    }
    double reviewMove = Math.abs(change(now.reviewClicks, then.reviewClicks));
    double clickMove = Math.abs(change(now.clicks, then.clicks));
    if (reviewMove >= clickMove) {
      lines.add(
          "Review clicks moved "
              + formatChange(change(now.reviewClicks, then.reviewClicks))
              + " versus the previous window. These are clicks, not published reviews.");
    } else {
      lines.add(
          "Clicks moved "
              + formatChange(change(now.clicks, then.clicks))
              + " versus the previous window.");
    }
    Map<String, Totals> placements = group(rows, "placement", ZoneId.of("UTC"));
    Totals menu = placements.getOrDefault("menu", Totals.EMPTY);
    Totals bill = placements.getOrDefault("review", Totals.EMPTY);
    double menuRate = rate(menu.clicks, menu.scans);
    double billRate = rate(bill.clicks, bill.scans);
    if (billRate >= menuRate) {
      lines.add(
          "Receipt converts better than the table card. Receipt click rate is "
              + pct(billRate)
              + ". Table card is "
              + pct(menuRate)
              + ".");
    } else {
      lines.add(
          "Table card converts better than the receipt. Table card click rate is "
              + pct(menuRate)
              + ". Receipt is "
              + pct(billRate)
              + ".");
    }
    double drop = funnel.scan().count() == 0 ? 0 : 1.0 - (double) funnel.click().count() / funnel.scan().count();
    lines.add("Most people leave after the scan. " + pct(drop) + " of unique scanners do not click.");
    return lines;
  }

  static LocalDate day(String value) {
    if (value == null || value.isBlank()) return null;
    try {
      return LocalDate.parse(value);
    } catch (DateTimeParseException ex) {
      throw new IllegalArgumentException("Use a real date.");
    }
  }

  static Window window(int days, ZoneId zone, LocalDate from, LocalDate to) {
    if ((from == null) != (to == null)) {
      throw new IllegalArgumentException("Choose both a start and an end date.");
    }
    LocalDate today = LocalDate.now(zone);
    int requested = Math.max(1, Math.min(days, 90));
    LocalDate endDay = to == null ? today : to;
    LocalDate startDay = from == null ? endDay.minusDays(requested - 1L) : from;
    if (startDay.isAfter(today) || endDay.isAfter(today)) {
      throw new IllegalArgumentException("Dates cannot be in the future.");
    }
    if (startDay.isAfter(endDay)) {
      throw new IllegalArgumentException("The start date is after the end date.");
    }
    int span = (int) ChronoUnit.DAYS.between(startDay, endDay) + 1;
    if (span > 90) throw new IllegalArgumentException("Choose 90 days or fewer.");
    long start = startDay.atStartOfDay(zone).toInstant().toEpochMilli();
    long end = endDay.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
    return new Window(startDay, endDay, start, end, span);
  }

  private static Window previousWindow(Window current, ZoneId zone) {
    LocalDate endDay = current.startDay.minusDays(1);
    LocalDate startDay = endDay.minusDays(current.days() - 1L);
    long from = startDay.atStartOfDay(zone).toInstant().toEpochMilli();
    long to = current.from;
    return new Window(startDay, endDay, from, to, current.days());
  }

  private static boolean isReviewClick(EventRow row) {
    return "click".equals(row.name()) && "review".equals(row.target());
  }

  private static double rate(long part, long whole) {
    return whole == 0 ? 0 : (double) part / whole;
  }

  private static double change(double current, double previous) {
    if (previous == 0) return current == 0 ? 0 : 1;
    return (current - previous) / previous;
  }

  private static String formatChange(double change) {
    long pct = Math.round(change * 100);
    if (pct == 0) return "0%";
    return (pct > 0 ? "up " : "down ") + Math.abs(pct) + "%";
  }

  private static String pct(double rate) {
    return String.format(Locale.ENGLISH, "%.1f%%", rate * 100);
  }

  private static String relative(long at, long now) {
    long minutes = Math.max(0, (now - at) / 60_000L);
    if (minutes <= 0) return "Just now";
    if (minutes == 1) return "1 minute ago";
    return minutes + " minutes ago";
  }

  static String labelFor(String dimension, String key) {
    if (key == null) return "—";
    return switch (dimension) {
      case "placement" ->
          switch (key) {
            case "menu" -> "Table card";
            case "review" -> "Receipt";
            default -> key;
          };
      case "target" ->
          switch (key) {
            case "review" -> "Google review";
            case "reserve" -> "Reservation";
            case "call" -> "Call";
            case "directions" -> "Directions";
            case "menu" -> "Menu";
            case "message" -> "Message";
            case "left" -> "Left without a click";
            case "link" -> "Link";
            default -> key;
          };
      case "device" ->
          switch (key) {
            case "phone" -> "Phone";
            case "desk" -> "Computer";
            default -> key;
          };
      default -> key;
    };
  }

  private static final class MutableDay {
    final LocalDate date;
    long scans;
    long clicks;
    long reviewClicks;
    final Set<String> visitors = new HashSet<>();
    final Set<String> clickers = new HashSet<>();

    MutableDay(LocalDate date) {
      this.date = date;
    }

    DayPoint freeze() {
      return new DayPoint(
          DAY_LABEL.format(date),
          date.toString(),
          scans,
          visitors.size(),
          clicks,
          clickers.size(),
          reviewClicks,
          rate(reviewClicks, scans));
    }
  }

  record Window(LocalDate startDay, LocalDate endDay, long from, long to, int days) {}

  private record Totals(long scans, long visitors, long clicks, long clickers, long reviewClicks) {
    static final Totals EMPTY = new Totals(0, 0, 0, 0, 0);
  }

  public record CompanySummary(
      String slug, String name, String category, String timezone, boolean googleConnected) {}

  public record MetricDef(String id, String label, String hint) {}

  public record KpiCard(
      String id,
      String label,
      double value,
      double previous,
      double change,
      boolean percent,
      double[] sparkline,
      String hint) {}

  public record DayPoint(
      String label,
      String date,
      long scans,
      long visitors,
      long clicks,
      long clickers,
      long reviewClicks,
      double reviewRate) {}

  public record DeviceUnique(
      String key,
      String label,
      long scans,
      long uniqueScanners,
      long clicks,
      long uniqueClickers,
      double uniqueScannerChange,
      double uniqueClickerChange) {}

  public record FunnelStep(String id, String label, long count, double ofFirst, double ofPrevious) {}

  public record Funnel(FunnelStep scan, FunnelStep click, FunnelStep review) {}

  public record NamedCount(String key, String label, long value, double share) {}

  public record ActivityItem(
      String atLabel,
      long at,
      String kind,
      String placementLabel,
      String placement,
      String targetLabel,
      String target,
      String deviceLabel,
      String device,
      String language) {}

  public record ReviewGlance(
      boolean connected,
      long newReviews,
      double averageStars,
      Double lifetimeAverage,
      Integer lifetimeCount) {}

  public record DashboardResponse(
      String company,
      String companyName,
      int days,
      String from,
      String to,
      String compareFrom,
      String compareTo,
      List<MetricDef> metrics,
      List<KpiCard> kpis,
      List<DayPoint> series,
      List<DayPoint> previousSeries,
      Funnel funnel,
      List<NamedCount> topPlacements,
      List<NamedCount> topTargets,
      List<DeviceUnique> byDevice,
      List<String> observations,
      List<ActivityItem> recent,
      ReviewGlance reviews) {}

  public record BreakdownRow(
      String key,
      String label,
      long scans,
      long visitors,
      long clicks,
      long clickers,
      double clickRate,
      long reviewClicks,
      double reviewRate,
      double share,
      double change) {}

  public record BreakdownResponse(String company, int days, String dimension, List<BreakdownRow> rows) {}

  public record ActivityResponse(
      String company, int days, String from, String to, String timezone, List<ActivityItem> items) {}

  public record FunnelResponse(
      String company,
      int days,
      Funnel funnel,
      Map<String, Funnel> byDevice,
      List<DayPoint> reviewRateSeries) {}

  public record JourneysResponse(
      String company,
      int days,
      long scannedVisitors,
      List<NamedCount> firstSteps,
      List<NamedCount> paths) {}

  public record ResultDay(String label, String date, long reviewClicks, long published) {}

  public record PlacementResult(String key, String label, long reviewClicks) {}

  public record ResultsResponse(
      String company,
      String timezone,
      int days,
      String from,
      String to,
      boolean connected,
      long reviewClicks,
      long previousReviewClicks,
      long published,
      long previousPublished,
      double publishedPerHundred,
      long sameCalendarDay,
      List<ResultDay> series,
      List<PlacementResult> placements) {}

  public record LivePerson(String seen, String placement, String device, String lastAction) {}

  public record LiveResponse(
      String company,
      long onPageNow,
      long opens30m,
      long reviewClicks30m,
      long otherClicks30m,
      List<NamedCount> opens,
      List<LivePerson> people) {}
}
