package qr.desk;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientResponseException;

/** QR-26: tenant export/purge through desk so owners only touch their own company. */
@RestController
public class PrivacyDeskController {
  private final ManageAuth auth;
  private final AnalyticsClient analytics;
  private final CatalogClient catalog;

  public PrivacyDeskController(ManageAuth auth, AnalyticsClient analytics, CatalogClient catalog) {
    this.auth = auth;
    this.analytics = analytics;
    this.catalog = catalog;
  }

  @GetMapping("/api/privacy/export")
  public ResponseEntity<?> export(HttpServletRequest request, @RequestParam String company) {
    Account account = auth.current(request);
    if (account == null) return ResponseEntity.status(401).build();
    if (!allowed(account, company)) return ResponseEntity.status(403).build();
    try {
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("company", company);
      out.put("analytics", analytics.privacyExport(company));
      try {
        out.put("profile", catalog.profile(company));
      } catch (RuntimeException ignored) {
        out.put("profile", null);
      }
      return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(out);
    } catch (RestClientResponseException error) {
      return ResponseEntity.status(error.getStatusCode()).body(error.getResponseBodyAsByteArray());
    }
  }

  @PostMapping("/api/privacy/purge")
  public ResponseEntity<?> purge(HttpServletRequest request, @RequestParam String company) {
    Account account = auth.current(request);
    if (account == null) return ResponseEntity.status(401).build();
    if (!allowed(account, company)) return ResponseEntity.status(403).build();
    if (!auth.csrfOk(request)) {
      return ResponseEntity.status(403)
          .contentType(MediaType.APPLICATION_JSON)
          .body(Map.of("message", "The form expired. Try again."));
    }
    try {
      return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(analytics.privacyPurge(company));
    } catch (RestClientResponseException error) {
      return ResponseEntity.status(error.getStatusCode()).body(error.getResponseBodyAsByteArray());
    }
  }

  private static boolean allowed(Account account, String company) {
    if (company == null || !company.matches("[a-z0-9-]{2,40}")) return false;
    if (account.operator()) return true;
    String own = account.companySlug() == null ? "" : account.companySlug().trim();
    return own.equals(company);
  }
}
