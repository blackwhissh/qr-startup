package qr.analytics;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
public class ReviewSyncService {
  private final CompanyRepository companies;
  private final ReviewStore reviews;
  private final JsonMapper mapper = JsonMapper.builder().build();
  private final HttpClient http = HttpClient.newHttpClient();
  private final boolean demoFixtures;
  private final GoogleConnectionService connections;
  private final GoogleMockReviews mockReviews;
  private final org.springframework.jdbc.core.JdbcTemplate jdbc;
  private final boolean mock;

  @Value("${analytics.google.access-token:}")
  private String accessToken;

  public ReviewSyncService(
      CompanyRepository companies,
      ReviewStore reviews,
      GoogleConnectionService connections,
      GoogleMockReviews mockReviews,
      org.springframework.jdbc.core.JdbcTemplate jdbc,
      @Value("${analytics.demo-fixtures:false}") boolean demoFixtures,
      @Value("${karte.google.mock:true}") boolean mock) {
    this.companies = companies;
    this.reviews = reviews;
    this.connections = connections;
    this.mockReviews = mockReviews;
    this.jdbc = jdbc;
    this.demoFixtures = demoFixtures;
    this.mock = mock;
  }

  public SyncResult sync(String slug) {
    Company company =
        companies.findBySlug(slug).orElseThrow(() -> new UnknownCompanyException(slug));
    if (connections.revoked(slug)) {
      return SyncResult.disconnected("Google sync is revoked for this location.");
    }
    if (connections.active(slug)) {
      try {
        if (mock) return syncMock(company);
        return syncGoogle(company, connections.freshAccess(slug));
      } catch (Exception error) {
        markStale(company.id());
        return SyncResult.failed(shortError(error));
      }
    }
    if (!company.googleConnected()
        && (company.googleAccountId() == null || company.googleAccountId().isBlank())) {
      return SyncResult.disconnected("Google is not connected for this company.");
    }

    boolean fixtureAccount = "fixture-account".equals(company.googleAccountId());
    if (accessToken == null || accessToken.isBlank() || fixtureAccount) {
      if (demoFixtures) {
        return syncFixture(company);
      }
      // Live path: never fabricate reviews. Keep any prior real sync rows intact.
      return SyncResult.failed(
          "Google credentials are missing. Reconnect the Business Profile to sync reviews.");
    }
    try {
      return syncGoogle(company, accessToken);
    } catch (Exception error) {
      return SyncResult.failed(shortError(error));
    }
  }

  /** Sample reviews for local demo dashboards only; no-op when demo fixtures are off (QR-23). */
  public void ensureFixture(Company company) {
    if (!demoFixtures) return;
    if (!company.googleConnected()) return;
    if (reviews.count(company.id()) > 0) return;
    syncFixture(company);
  }

  private SyncResult syncFixture(Company company) {
    reviews.deleteFixtures(company.id());
    long now = System.currentTimeMillis();
    List<ReviewStore.ReviewRow> rows = fixtureRows(now);
    for (ReviewStore.ReviewRow row : rows) {
      reviews.upsert(company.id(), row);
    }
    companies.recordSync(company.id(), 4.7, 326, now);
    return SyncResult.ok(rows.size(), true);
  }

  private SyncResult syncMock(Company company) {
    List<ReviewStore.ReviewRow> collected = new ArrayList<>();
    String pageToken = null;
    Double average = null;
    Integer total = null;
    java.util.Set<String> seenPages = new java.util.LinkedHashSet<>();
    do {
      GoogleMockReviews.Page page = fetchMock(company.slug(), pageToken);
      if (page.averageRating() != null) average = page.averageRating();
      if (page.totalReviewCount() != null) total = page.totalReviewCount();
      for (Map<String, Object> node : page.reviews()) {
        collected.add(fromMock(node));
      }
      String next = page.nextPageToken();
      if (next != null && !seenPages.add(next)) break;
      pageToken = next;
    } while (pageToken != null && !pageToken.isBlank());
    return commit(company, collected, average, total);
  }

  private GoogleMockReviews.Page fetchMock(String slug, String pageToken) {
    RuntimeException last = null;
    for (int attempt = 1; attempt <= 3; attempt++) {
      try {
        return mockReviews.page(slug, pageToken);
      } catch (RuntimeException error) {
        last = error;
      }
    }
    throw last == null ? new IllegalStateException("Mock review page failed.") : last;
  }

  private SyncResult syncGoogle(Company company, String token) throws Exception {
    String parent =
        "accounts/" + company.googleAccountId() + "/locations/" + company.googleLocationId();
    String pageToken = null;
    Double average = null;
    Integer total = null;
    List<ReviewStore.ReviewRow> collected = new ArrayList<>();
    java.util.Set<String> seenPages = new java.util.LinkedHashSet<>();
    do {
      JsonNode root = fetchGoogle(parent, token, pageToken);
      if (root.has("averageRating")) average = root.get("averageRating").asDouble();
      if (root.has("totalReviewCount")) total = root.get("totalReviewCount").asInt();
      JsonNode list = root.get("reviews");
      if (list != null && list.isArray()) {
        for (JsonNode node : list) collected.add(fromGoogle(node));
      }
      JsonNode tokenNode = root.get("nextPageToken");
      pageToken = tokenNode == null || tokenNode.isNull() ? null : tokenNode.asString();
      if (pageToken != null && pageToken.isBlank()) pageToken = null;
      if (pageToken != null && !seenPages.add(pageToken)) break;
    } while (pageToken != null);
    return commit(company, collected, average, total);
  }

  private JsonNode fetchGoogle(String parent, String token, String pageToken) throws Exception {
    Exception last = null;
    for (int attempt = 1; attempt <= 3; attempt++) {
      try {
        String url =
            "https://mybusiness.googleapis.com/v4/"
                + parent
                + "/reviews?pageSize=50"
                + (pageToken == null ? "" : "&pageToken=" + pageToken);
        HttpRequest request =
            HttpRequest.newBuilder(URI.create(url))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 401 || response.statusCode() == 403) {
          throw new IllegalStateException("Google rejected the access token. Renew the Business Profile connection.");
        }
        if (response.statusCode() >= 500) {
          throw new IllegalStateException("Google rejected the sync (" + response.statusCode() + ").");
        }
        if (response.statusCode() >= 400) {
          throw new IllegalStateException("Google rejected the sync (" + response.statusCode() + ").");
        }
        return mapper.readTree(response.body());
      } catch (Exception error) {
        last = error;
        if (error.getMessage() != null && error.getMessage().contains("access token")) throw error;
      }
    }
    throw last == null ? new IllegalStateException("The Google sync failed.") : last;
  }

  private SyncResult commit(
      Company company, List<ReviewStore.ReviewRow> collected, Double average, Integer total) {
    java.util.Set<String> ids = new java.util.LinkedHashSet<>();
    int imported = 0;
    for (ReviewStore.ReviewRow row : collected) {
      if (row.reviewId() == null || row.reviewId().isBlank() || !ids.add(row.reviewId())) continue;
      reviews.upsert(company.id(), row);
      imported += 1;
    }
    companies.recordSync(
        company.id(),
        average == null ? 0 : average,
        total == null ? imported : total,
        System.currentTimeMillis());
    reviews.deleteFixtures(company.id());
    clearStale(company.id());
    return SyncResult.ok(imported, false);
  }

  private void markStale(long companyId) {
    jdbc.update("delete from review_sync_state where company_id = ?", companyId);
    jdbc.update(
        "insert into review_sync_state (company_id, stale, last_attempt_at) values (?, true, ?)",
        companyId,
        System.currentTimeMillis());
  }

  private void clearStale(long companyId) {
    jdbc.update("delete from review_sync_state where company_id = ?", companyId);
    jdbc.update(
        "insert into review_sync_state (company_id, stale, last_attempt_at) values (?, false, ?)",
        companyId,
        System.currentTimeMillis());
  }

  public boolean stale(long companyId) {
    List<Boolean> rows =
        jdbc.query(
            "select stale from review_sync_state where company_id = ?",
            (rs, n) -> rs.getBoolean(1),
            companyId);
    return !rows.isEmpty() && rows.get(0);
  }

  private static ReviewStore.ReviewRow fromMock(Map<String, Object> node) {
    Object reviewer = node.get("reviewer");
    String name = "Anonymous";
    if (reviewer instanceof Map<?, ?> map && map.get("displayName") != null) {
      name = String.valueOf(map.get("displayName"));
    }
    int stars = node.get("starRating") instanceof Number number ? number.intValue() : 0;
    long now = System.currentTimeMillis();
    return new ReviewStore.ReviewRow(
        String.valueOf(node.get("reviewId")),
        name,
        stars,
        node.get("comment") == null ? "" : String.valueOf(node.get("comment")),
        now,
        now,
        "",
        null,
        "none",
        "google");
  }

  private static ReviewStore.ReviewRow fromGoogle(JsonNode node) {
    String reviewId = text(node, "reviewId");
    JsonNode reviewerNode = node.get("reviewer");
    String reviewer =
        reviewerNode == null ? "Anonymous" : text(reviewerNode, "displayName");
    if (reviewer == null || reviewer.isBlank()) reviewer = "Anonymous";
    int stars = stars(text(node, "starRating"));
    String comment = text(node, "comment");
    long created = parseTime(text(node, "createTime"));
    long updated = parseTime(text(node, "updateTime"));
    JsonNode reply = node.get("reviewReply");
    String replyText = reply == null ? "" : text(reply, "comment");
    Long replyUpdated =
        reply == null || reply.get("updateTime") == null
            ? null
            : parseTime(text(reply, "updateTime"));
    String replyState = replyText.isBlank() ? "none" : "replied";
    return new ReviewStore.ReviewRow(
        reviewId,
        reviewer,
        stars,
        comment,
        created,
        updated,
        replyText,
        replyUpdated,
        replyState,
        "google");
  }

  private static List<ReviewStore.ReviewRow> fixtureRows(long now) {
    List<Object[]> raw =
        List.of(
            new Object[] {
              "fx-1",
              "Marta K.",
              5,
              "Breakfast was calm and the cake was excellent. We will come back on Saturday.",
              1,
              "Thank you, Marta. Saturday mornings are the best time for that cake.",
              2L
            },
            new Object[] {
              "fx-2",
              "Jonas P.",
              4,
              "Good coffee. The table by the window was a little tight.",
              2,
              "",
              null
            },
            new Object[] {
              "fx-3",
              "Nino B.",
              5,
              "Staff remembered our usual order. That is rare.",
              3,
              "Glad we did. See you next week.",
              1L
            },
            new Object[] {
              "fx-4",
              "Luka S.",
              2,
              "Waited twenty minutes for two coffees at noon. Food was fine after that.",
              4,
              "",
              null
            },
            new Object[] {"fx-5", "Anonymous", 5, "", 6, "Thank you for the five stars.", 26L},
            new Object[] {
              "fx-6",
              "Elena V.",
              3,
              "Nice room, uneven service between lunch and dinner.",
              8,
              "",
              null
            },
            new Object[] {
              "fx-7",
              "David H.",
              4,
              "The fish plate was the best thing we ordered.",
              12,
              "The kitchen will be glad to hear that.",
              5L
            },
            new Object[] {
              "fx-8", "Anonymous", 1, "Cold food and no one checked on the table.", 18, "", null
            });
    List<ReviewStore.ReviewRow> rows = new ArrayList<>();
    for (Object[] item : raw) {
      long created = now - ((Number) item[4]).longValue() * 86_400_000L;
      String reply = (String) item[5];
      Long replyHours = (Long) item[6];
      Long replyUpdated = replyHours == null ? null : created + replyHours * 3_600_000L;
      rows.add(
          new ReviewStore.ReviewRow(
              (String) item[0],
              (String) item[1],
              (Integer) item[2],
              (String) item[3],
              created,
              created,
              reply,
              replyUpdated,
              reply.isBlank() ? "none" : "replied",
              "fixture"));
    }
    return rows;
  }

  private static String text(JsonNode node, String field) {
    if (node == null) return "";
    JsonNode value = node.get(field);
    return value == null || value.isNull() ? "" : value.asString("");
  }

  private static int stars(String value) {
    return switch (value) {
      case "ONE" -> 1;
      case "TWO" -> 2;
      case "THREE" -> 3;
      case "FOUR" -> 4;
      case "FIVE" -> 5;
      default -> 0;
    };
  }

  private static long parseTime(String value) {
    if (value == null || value.isBlank()) return System.currentTimeMillis();
    return Instant.parse(value).toEpochMilli();
  }

  private static String shortError(Exception error) {
    String message = error.getMessage();
    if (message == null || message.isBlank()) return "The Google sync failed.";
    return message.length() > 180 ? message.substring(0, 180) : message;
  }

  public record SyncResult(
      boolean ok, boolean fixture, boolean disconnected, int imported, String message) {
    static SyncResult ok(int imported, boolean fixture) {
      return new SyncResult(true, fixture, false, imported, null);
    }

    static SyncResult disconnected(String message) {
      return new SyncResult(false, false, true, 0, message);
    }

    static SyncResult failed(String message) {
      return new SyncResult(false, false, false, 0, message);
    }
  }
}