package qr.analytics;

public record Company(
    long id,
    String slug,
    String name,
    String category,
    String timezone,
    String locale,
    String googleAccountId,
    String googleLocationId,
    Double googleAverageRating,
    Integer googleTotalReviewCount,
    Long lastReviewSyncAt,
    boolean googleConnected) {}
