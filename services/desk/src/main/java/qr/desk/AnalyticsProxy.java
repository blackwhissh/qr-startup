package qr.desk;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@RestController
public class AnalyticsProxy {
  private final ManageAuth auth;
  private final AnalyticsClient analytics;
  private final AccessPolicy access;

  public AnalyticsProxy(ManageAuth auth, AnalyticsClient analytics, AccessPolicy access) {
    this.auth = auth;
    this.analytics = analytics;
    this.access = access;
  }

  @GetMapping("/api/companies")
  public ResponseEntity<?> companies(HttpServletRequest request) {
    Account account = auth.current(request);
    if (account == null) return ResponseEntity.status(401).build();
    List<AnalyticsClient.CompanySummary> list = analytics.companies();
    if (!account.operator()) {
      list = list.stream().filter(item -> access.slugs(account).contains(item.slug())).toList();
    }
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(list);
  }

  @RequestMapping({"/api/analytics/**", "/api/reviews", "/api/reviews/sync"})
  public ResponseEntity<byte[]> forward(HttpServletRequest request) throws IOException {
    Account account = auth.current(request);
    if (account == null) return ResponseEntity.status(401).build();
    // QR-21 defense in depth: never proxy another owner's company even if a filter is bypassed.
    if (!account.operator()) {
      String company = request.getParameter("company");
      String chosen = company == null ? "" : company.trim();
      boolean export = request.getRequestURI().contains("/api/analytics/export");
      AccessPolicy.Capability capability =
          export ? AccessPolicy.Capability.EXPORT : AccessPolicy.Capability.VIEW;
      if (chosen.isEmpty() || !access.allows(account, chosen, capability)) {
        return ResponseEntity.status(403).build();
      }
      if ("POST".equalsIgnoreCase(request.getMethod())
          && request.getRequestURI().endsWith("/api/reviews/sync")) {
        return ResponseEntity.status(403).build();
      }
    }
    String path = request.getRequestURI();
    if (request.getQueryString() != null) path = path + "?" + request.getQueryString();
    byte[] body = request.getInputStream().readAllBytes();
    RestClient.RequestBodySpec call =
        analytics.http().method(HttpMethod.valueOf(request.getMethod())).uri(path);
    if (request.getContentType() != null) call = call.contentType(MediaType.parseMediaType(request.getContentType()));
    if (body.length > 0) call = call.body(body);
    try {
      return call.exchange(
          (req, res) -> {
            byte[] bytes = res.getBody().readAllBytes();
            HttpHeaders headers = new HttpHeaders();
            MediaType type = res.getHeaders().getContentType();
            if (type != null) headers.setContentType(type);
            String disposition = res.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION);
            if (disposition != null) headers.set(HttpHeaders.CONTENT_DISPOSITION, disposition);
            return ResponseEntity.status(res.getStatusCode()).headers(headers).cacheControl(CacheControl.noStore()).body(bytes);
          });
    } catch (RestClientResponseException error) {
      return ResponseEntity.status(error.getStatusCode()).body(error.getResponseBodyAsByteArray());
    } catch (org.springframework.web.client.RestClientException error) {
      return ResponseEntity.status(502).build();
    }
  }
}
