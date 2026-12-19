package qr.analytics;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

/** QR-66: seven-day menu engagement and placement health for one company. */
@Service
public class WeeklyReportService {
  private final CompanyRepository companies;
  private final EventStore events;
  private final PlacementLookup placements;

  public WeeklyReportService(CompanyRepository companies, EventStore events, PlacementLookup placements) {
    this.companies = companies;
    this.events = events;
    this.placements = placements;
  }

  public record File(String filename, String mediaType, byte[] bytes) {}

  public Map<String, Object> report(String slug) {
    Company company =
        companies.findBySlug(slug).orElseThrow(() -> new IllegalArgumentException("Unknown company."));
    ZoneId zone = ZoneId.of(company.timezone());
    LocalDate to = LocalDate.now(zone);
    LocalDate from = to.minusDays(6);
    long start = from.atStartOfDay(zone).toInstant().toEpochMilli();
    long end = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();

    Map<String, Integer> itemOpens = new LinkedHashMap<>();
    int qualified = 0;
    Map<String, int[]> activity = new LinkedHashMap<>();
    for (EventStore.EventRow event : events.load(company.id(), start, end)) {
      String target = event.target() == null ? "" : event.target();
      if ("click".equals(event.name())) {
        qualified++;
        if (target.startsWith("item:") && target.length() > 5) {
          itemOpens.merge(target.substring(5), 1, Integer::sum);
        }
      }
    }
    for (EventStore.AttributedEvent event : events.loadAttributed(company.id(), start, end)) {
      String id = event.placementId() == null || event.placementId().isBlank() ? "legacy" : event.placementId();
      int[] pair = activity.computeIfAbsent(id, ignored -> new int[2]);
      if ("scan".equals(event.name())) pair[0]++;
      else if ("click".equals(event.name())) pair[1]++;
    }

    List<Map<String, Object>> items = new ArrayList<>();
    itemOpens.forEach(
        (id, count) -> {
          Map<String, Object> row = new LinkedHashMap<>();
          row.put("itemId", id);
          row.put("opens", count);
          items.add(row);
        });

    List<Map<String, Object>> codes = new ArrayList<>();
    for (PlacementLookup.Placement code : placements.list(slug)) {
      int[] pair = activity.getOrDefault(code.id(), new int[2]);
      codes.add(codeRow(code.id(), code.label(), pair[0], pair[1], code.paused()));
      activity.remove(code.id());
    }
    activity.forEach(
        (id, pair) -> codes.add(codeRow(id, id, pair[0], pair[1], false)));

    Map<String, Object> body = new LinkedHashMap<>();
    body.put("company", slug);
    body.put("from", from.toString());
    body.put("to", to.toString());
    body.put("timezone", company.timezone());
    body.put("qualifiedActions", qualified);
    body.put("itemOpens", items);
    body.put("placements", codes);
    body.put(
        "note",
        "A quiet code is marked inspect. Inactivity alone is not a fault.");
    return body;
  }

  public File export(String slug, String format) {
    String type = format == null ? "" : format.trim().toLowerCase(Locale.ROOT);
    if (!type.equals("pdf") && !type.equals("xlsx")) {
      throw new IllegalArgumentException("Choose PDF or Excel.");
    }
    Map<String, Object> report = report(slug);
    List<List<String>> itemRows = new ArrayList<>();
    for (Object raw : (List<?>) report.get("itemOpens")) {
      Map<?, ?> row = (Map<?, ?>) raw;
      itemRows.add(List.of(String.valueOf(row.get("itemId")), String.valueOf(row.get("opens"))));
    }
    if (itemRows.isEmpty()) itemRows.add(List.of("none", "0"));
    List<List<String>> codeRows = new ArrayList<>();
    for (Object raw : (List<?>) report.get("placements")) {
      Map<?, ?> row = (Map<?, ?>) raw;
      codeRows.add(
          List.of(
              String.valueOf(row.get("placementId")),
              String.valueOf(row.get("opens")),
              String.valueOf(row.get("actions")),
              String.valueOf(row.get("health"))));
    }
    if (codeRows.isEmpty()) codeRows.add(List.of("none", "0", "0", "inspect"));
    List<ReportFiles.Sheet> sheets =
        List.of(
            new ReportFiles.Sheet(
                "Weekly",
                List.of(
                    new ReportFiles.Block(
                        "Qualified actions",
                        List.of("Metric", "Count"),
                        List.of(
                            List.of("Qualified actions", String.valueOf(report.get("qualifiedActions"))),
                            List.of("From", String.valueOf(report.get("from"))),
                            List.of("To", String.valueOf(report.get("to"))))),
                    new ReportFiles.Block("Item opens", List.of("Item", "Opens"), itemRows),
                    new ReportFiles.Block(
                        "Placement health",
                        List.of("Code", "Opens", "Actions", "Health"),
                        codeRows))));
    String title = slug + " weekly menu report";
    String subtitle = report.get("from") + " to " + report.get("to") + ". " + report.get("note");
    byte[] bytes =
        type.equals("pdf")
            ? ReportFiles.pdf(title, subtitle, sheets)
            : ReportFiles.xlsx(title, subtitle, sheets);
    String media =
        type.equals("pdf")
            ? "application/pdf"
            : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    return new File(slug + "-weekly." + type, media, bytes);
  }

  private static Map<String, Object> codeRow(String id, String label, int opens, int actions, boolean paused) {
    Map<String, Object> row = new LinkedHashMap<>();
    row.put("placementId", id);
    row.put("label", label == null || label.isBlank() ? id : label);
    row.put("opens", opens);
    row.put("actions", actions);
    String health;
    if (paused) health = "paused";
    else if (opens == 0 && actions == 0) health = "inspect";
    else health = "active";
    row.put("health", health);
    return row;
  }

  static boolean containsBrokenClaim(byte[] bytes) {
    String text = new String(bytes, StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
    return text.contains("broken");
  }
}
