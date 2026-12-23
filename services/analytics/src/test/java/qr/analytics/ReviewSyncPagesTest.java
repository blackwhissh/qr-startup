package qr.analytics;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** QR-64: repeated pages stay unique, a failed sync keeps the last good reviews and marks stale. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:analytics-review-sync;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "internal.token=test-internal-token",
      "karte.google.mock=true",
      "analytics.demo-fixtures=false"
    })
class ReviewSyncPagesTest {
  @Autowired private CompanyRepository companies;
  @Autowired private GoogleConnectionService connections;
  @Autowired private GoogleMockReviews mock;
  @Autowired private ReviewSyncService sync;
  @Autowired private ReviewStore reviews;
  @Autowired private ReviewService pages;

  @Test
  void repeatedPagesDoNotDuplicateAndFailureKeepsLastGoodReviews() {
    companies.insert("sync-cafe", "Sync Cafe", "cafe", "Europe/Berlin", "de");
    connections.connect(
        "sync-cafe", "acct", "loc", "refresh", "access", Instant.now().toEpochMilli() + 60_000);
    mock.put(
        "sync-cafe",
        List.of(
            new GoogleMockReviews.Page(GoogleMockReviews.one("rev-1", "Ada", 5), "page-2", 5.0, 2),
            new GoogleMockReviews.Page(
                List.of(
                    Map.of("reviewId", "rev-1", "reviewer", Map.of("displayName", "Ada"), "starRating", 5, "comment", "Again"),
                    Map.of("reviewId", "rev-2", "reviewer", Map.of("displayName", "Ben"), "starRating", 4, "comment", "Good")),
                null,
                4.5,
                2)));

    assertThat(sync.sync("sync-cafe").ok()).isTrue();
    assertThat(sync.sync("sync-cafe").ok()).isTrue();
    long companyId = companies.findBySlug("sync-cafe").orElseThrow().id();
    assertThat(reviews.count(companyId)).isEqualTo(2);
    assertThat(pages.page("sync-cafe", 28, 0, "any", "any", "", "newest").freshness()).isEqualTo("fresh");

    mock.failTimes("sync-cafe", 3);
    ReviewSyncService.SyncResult failed = sync.sync("sync-cafe");
    assertThat(failed.ok()).isFalse();
    assertThat(reviews.count(companyId)).isEqualTo(2);
    ReviewService.ReviewPage stale = pages.page("sync-cafe", 28, 0, "any", "any", "", "newest");
    assertThat(stale.stale()).isTrue();
    assertThat(stale.freshness()).isEqualTo("stale");
    assertThat(stale.items()).extracting(ReviewService.ReviewItem::reviewId).containsExactlyInAnyOrder("rev-1", "rev-2");
  }
}
