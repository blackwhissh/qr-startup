package qr.analytics;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** QR-63: one encrypted Google connection per location. Revocation stops sync. */
@Service
public class GoogleConnectionService {
  private final CompanyRepository companies;
  private final GoogleConnectionStore store;
  private final GoogleSecretBox secrets;
  private final boolean mock;

  public GoogleConnectionService(
      CompanyRepository companies,
      GoogleConnectionStore store,
      GoogleSecretBox secrets,
      @Value("${karte.google.mock:true}") boolean mock) {
    this.companies = companies;
    this.store = store;
    this.secrets = secrets;
    this.mock = mock;
  }

  public Map<String, Object> connect(
      String slug, String accountId, String locationId, String refreshToken, String accessToken, long expiresAt) {
    Company company = companies.findBySlug(slug).orElseThrow(() -> new UnknownCompanyException(slug));
    if (refreshToken == null || refreshToken.isBlank() || accessToken == null || accessToken.isBlank()) {
      throw new IllegalArgumentException("A refresh token and an access token are required.");
    }
    store.save(
        new GoogleConnectionStore.Row(
            company.id(),
            accountId == null ? "" : accountId.trim(),
            locationId == null ? "" : locationId.trim(),
            secrets.seal(refreshToken.trim()),
            secrets.seal(accessToken.trim()),
            expiresAt,
            0,
            false));
    companies.markGoogleConnected(company.id(), accountId, locationId);
    return status(slug);
  }

  public Map<String, Object> revoke(String slug) {
    Company company = companies.findBySlug(slug).orElseThrow(() -> new UnknownCompanyException(slug));
    store.find(company.id())
        .ifPresent(
            row ->
                store.save(
                    new GoogleConnectionStore.Row(
                        row.companyId(),
                        row.accountId(),
                        row.locationId(),
                        row.refreshCipher(),
                        row.accessCipher(),
                        row.accessExpiresAt(),
                        row.refreshCount(),
                        true)));
    companies.markGoogleDisconnected(company.id());
    return status(slug);
  }

  public Map<String, Object> status(String slug) {
    Company company = companies.findBySlug(slug).orElseThrow(() -> new UnknownCompanyException(slug));
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("company", slug);
    var row = store.find(company.id());
    boolean connected = row.isPresent() && !row.get().revoked();
    out.put("connected", connected);
    out.put("revoked", row.isPresent() && row.get().revoked());
    out.put("locationId", connected ? row.get().locationId() : "");
    out.put("refreshCount", row.map(GoogleConnectionStore.Row::refreshCount).orElse(0));
    out.put("syncEnabled", connected);
    return out;
  }

  /** Returns a usable access token, refreshing at most once when the stored access token has expired. */
  public String freshAccess(String slug) {
    Company company = companies.findBySlug(slug).orElseThrow(() -> new UnknownCompanyException(slug));
    GoogleConnectionStore.Row row =
        store.find(company.id()).orElseThrow(() -> new IllegalStateException("Google is not connected."));
    if (row.revoked()) throw new IllegalStateException("Google sync is revoked.");
    if (row.accessExpiresAt() > Instant.now().toEpochMilli()) return secrets.open(row.accessCipher());
    if (!mock) throw new IllegalStateException("Google refresh is not configured.");
    String refresh = secrets.open(row.refreshCipher());
    String next = "mock-access-" + (row.refreshCount() + 1) + "-" + refresh.length();
    store.save(
        new GoogleConnectionStore.Row(
            row.companyId(),
            row.accountId(),
            row.locationId(),
            row.refreshCipher(),
            secrets.seal(next),
            Instant.now().toEpochMilli() + 3_600_000L,
            row.refreshCount() + 1,
            false));
    return next;
  }

  public boolean active(String slug) {
    Company company = companies.findBySlug(slug).orElse(null);
    if (company == null) return false;
    return store.find(company.id()).filter(row -> !row.revoked()).isPresent();
  }

  public boolean revoked(String slug) {
    Company company = companies.findBySlug(slug).orElse(null);
    if (company == null) return false;
    return store.find(company.id()).filter(GoogleConnectionStore.Row::revoked).isPresent();
  }
}
