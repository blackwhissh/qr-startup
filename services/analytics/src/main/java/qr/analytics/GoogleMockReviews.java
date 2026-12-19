package qr.analytics;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** QR-64 local review pages. Used only while KARTE_GOOGLE_MOCK is true. */
@Component
public class GoogleMockReviews {
  private final Map<String, List<Page>> pages = new ConcurrentHashMap<>();
  private final Map<String, Integer> failuresLeft = new ConcurrentHashMap<>();

  public void put(String slug, List<Page> next) {
    pages.put(slug, next == null ? List.of() : List.copyOf(next));
  }

  public void failTimes(String slug, int times) {
    failuresLeft.put(slug, Math.max(0, times));
  }

  public Page page(String slug, String pageToken) {
    Integer left = failuresLeft.getOrDefault(slug, 0);
    if (left > 0) {
      failuresLeft.put(slug, left - 1);
      throw new IllegalStateException("Mock review page failed.");
    }
    List<Page> all = pages.getOrDefault(slug, List.of());
    if (all.isEmpty()) return new Page(List.of(), null, null, null);
    if (pageToken == null || pageToken.isBlank()) return all.get(0);
    for (int i = 0; i < all.size(); i++) {
      if (pageToken.equals(all.get(i).nextPageToken()) && i + 1 < all.size()) return all.get(i + 1);
      if (pageToken.equals("page-" + (i + 1)) && i < all.size()) return all.get(i);
    }
    return new Page(List.of(), null, null, null);
  }

  public record Page(List<Map<String, Object>> reviews, String nextPageToken, Double averageRating, Integer totalReviewCount) {
    public Page {
      reviews = reviews == null ? List.of() : List.copyOf(reviews);
    }
  }

  public static List<Map<String, Object>> one(String reviewId, String name, int stars) {
    List<Map<String, Object>> rows = new ArrayList<>();
    rows.add(Map.of("reviewId", reviewId, "reviewer", Map.of("displayName", name), "starRating", stars, "comment", "Saved review"));
    return rows;
  }
}
