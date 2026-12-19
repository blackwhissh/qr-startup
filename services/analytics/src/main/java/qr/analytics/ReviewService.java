package qr.analytics;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class ReviewService {
  private static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

  private final CompanyRepository companies;
  private final ReviewStore reviews;
  private final ReviewSyncService sync;

  public ReviewService(CompanyRepository companies, ReviewStore reviews, ReviewSyncService sync) {
    this.companies = companies;
    this.reviews = reviews;
    this.sync = sync;
  }

  public boolean stale(long companyId) {
    return sync.stale(companyId);
  }

  public ReviewPage page(
      String slug,
      int days,
      int stars,
      String reply,
      String text,
      String query,
      String sort) {
    return page(slug, days, null, null, stars, reply, text, query, sort);
  }

  public ReviewPage page(
      String slug,
      int days,
      LocalDate rangeFrom,
      LocalDate rangeTo,
      int stars,
      String reply,
      String text,
      String query,
      String sort) {
    Company company =
        companies.findBySlug(slug).orElseThrow(() -> new UnknownCompanyException(slug));
    // Empty connected companies stay empty — no fixture insert on read (QR-23).
    if (!company.googleConnected()) {
      return ReviewPage.disconnected(company.slug(), company.name());
    }

    ZoneId zone = ZoneId.of(company.timezone());
    AnalyticsService.Window current = AnalyticsService.window(days, zone, rangeFrom, rangeTo);
    days = current.days();
    LocalDate startDay = current.startDay();
    long from = current.from();
    long to = current.to();
    List<ReviewStore.ReviewRow> rows =
        reviews.list(company.id(), from, to, stars, reply, text, query, sort);

    long unanswered =
        rows.stream()
            .filter(row -> row.replyText() == null || row.replyText().isBlank())
            .count();
    double average =
        rows.isEmpty() ? 0 : rows.stream().mapToInt(ReviewStore.ReviewRow::stars).average().orElse(0);
    List<Long> replyHours = new ArrayList<>();
    long underHour = 0;
    long sameDay = 0;
    long later = 0;
    for (ReviewStore.ReviewRow row : rows) {
      if (row.replyText() == null || row.replyText().isBlank() || row.replyUpdatedAt() == null) continue;
      long hours = Math.max(0, (row.replyUpdatedAt() - row.createdAt()) / 3_600_000L);
      replyHours.add(hours);
      if (hours < 1) underHour += 1;
      else if (hours < 24) sameDay += 1;
      else later += 1;
    }
    Double median = median(replyHours);
    int[] distribution = new int[5];
    for (ReviewStore.ReviewRow row : rows) {
      if (row.stars() >= 1 && row.stars() <= 5) distribution[row.stars() - 1] += 1;
    }
    Map<LocalDate, Long> byDay = new LinkedHashMap<>();
    for (int i = 0; i < days; i += 1) byDay.put(startDay.plusDays(i), 0L);
    for (ReviewStore.ReviewRow row : rows) {
      LocalDate day = Instant.ofEpochMilli(row.createdAt()).atZone(zone).toLocalDate();
      byDay.computeIfPresent(day, (key, value) -> value + 1);
    }
    List<DayCount> series =
        byDay.entrySet().stream()
            .map(entry -> new DayCount(DAY.format(entry.getKey()), entry.getKey().toString(), entry.getValue()))
            .toList();

    long now = System.currentTimeMillis();
    List<ReviewItem> items =
        rows.stream()
            .map(
                row -> {
                  boolean hasReply = row.replyText() != null && !row.replyText().isBlank();
                  Long waitingDays =
                      hasReply
                          ? null
                          : Math.max(0, (now - row.createdAt()) / 86_400_000L);
                  Double repliedInHours =
                      hasReply && row.replyUpdatedAt() != null
                          ? Math.max(0, (row.replyUpdatedAt() - row.createdAt()) / 3_600_000.0)
                          : null;
                  return new ReviewItem(
                      row.reviewId(),
                      row.reviewerName() == null || row.reviewerName().isBlank()
                          ? "Anonymous"
                          : row.reviewerName(),
                      row.stars(),
                      row.comment() == null ? "" : row.comment(),
                      DAY.format(Instant.ofEpochMilli(row.createdAt()).atZone(zone)),
                      row.createdAt(),
                      row.replyText() == null ? "" : row.replyText(),
                      hasReply,
                      repliedInHours,
                      waitingDays,
                      row.source());
                })
            .toList();

    return new ReviewPage(
        company.slug(),
        company.name(),
        true,
        company.lastReviewSyncAt(),
        company.googleAverageRating(),
        company.googleTotalReviewCount(),
        rows.size(),
        average,
        unanswered,
        median,
        underHour,
        sameDay,
        later,
        distribution,
        series,
        items,
        null,
        sync.stale(company.id()),
        freshness(company.lastReviewSyncAt(), sync.stale(company.id())));
  }

  public ReviewSyncService.SyncResult sync(String slug) {
    return sync.sync(slug);
  }

  private static String freshness(Long lastSyncAt, boolean stale) {
    if (stale) return "stale";
    if (lastSyncAt == null) return "never";
    if (System.currentTimeMillis() - lastSyncAt > 24L * 60L * 60L * 1000L) return "stale";
    return "fresh";
  }

  private static Double median(List<Long> values) {
    if (values.isEmpty()) return null;
    values.sort(Comparator.naturalOrder());
    int middle = values.size() / 2;
    if (values.size() % 2 == 0) {
      return (values.get(middle - 1) + values.get(middle)) / 2.0;
    }
    return values.get(middle).doubleValue();
  }

  public record DayCount(String label, String date, long value) {}

  public record ReviewItem(
      String reviewId,
      String reviewerName,
      int stars,
      String comment,
      String createdLabel,
      long createdAt,
      String replyText,
      boolean replied,
      Double repliedInHours,
      Long waitingDays,
      String source) {}

  public record ReviewPage(
      String company,
      String companyName,
      boolean connected,
      Long lastSyncAt,
      Double lifetimeAverage,
      Integer lifetimeCount,
      long newReviews,
      double averageStars,
      long needsReply,
      Double medianReplyHours,
      long underHour,
      long sameDay,
      long later,
      int[] starDistribution,
      List<DayCount> series,
      List<ReviewItem> items,
      String message,
      boolean stale,
      String freshness) {
    static ReviewPage disconnected(String slug, String name) {
      return new ReviewPage(
          slug,
          name,
          false,
          null,
          null,
          null,
          0,
          0,
          0,
          null,
          0,
          0,
          0,
          new int[5],
          List.of(),
          List.of(),
          "Connect a manager of the verified Google location. A missing connection is not shown as a zero-star rating.",
          false,
          "disconnected");
    }
  }
}