package qr.content;

import java.time.Instant;

/** SQL-backed publishable brand document (system of record for menu/profile). */
public record BrandDocument(
    long companyId, String slug, String documentJson, long revision, long liveRevision, Instant updatedAt) {}
