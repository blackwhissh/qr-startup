package qr.desk;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class AnalyticsClient {
  private final RestClient http;

  public AnalyticsClient(@Value("${analytics.base-url}") String baseUrl, @Value("${internal.token}") String token) {
    this.http = RestClient.builder().baseUrl(baseUrl).defaultHeader("X-Internal-Token", token).build();
  }

  public RestClient http() {
    return http;
  }

  public List<CompanySummary> companies() {
    List<CompanySummary> rows =
        http.get().uri("/api/companies").retrieve().body(new ParameterizedTypeReference<>() {});
    return rows == null ? List.of() : rows;
  }

  public void register(String slug, String name, String category, String timezone, String locale) {
    try {
      http.post()
          .uri("/internal/companies")
          .contentType(MediaType.APPLICATION_JSON)
          .body(new Registration(slug, name, category, timezone, locale))
          .retrieve()
          .toBodilessEntity();
    } catch (RestClientResponseException error) {
      throw new BusinessService.ManageException("The analytics service could not record the business.");
    }
  }

  public void rename(String slug, String name) {
    try {
      http.put()
          .uri("/internal/companies/{slug}", slug)
          .contentType(MediaType.APPLICATION_JSON)
          .body(new Name(name))
          .retrieve()
          .toBodilessEntity();
    } catch (RestClientResponseException error) {
      throw new BusinessService.ManageException("Saved the page, but the analytics name was not updated.");
    }
  }

  public Map<String, Object> results(String slug, int days) {
    try {
      @SuppressWarnings("unchecked")
      Map<String, Object> body =
          http.get()
              .uri(
                  builder ->
                      builder.path("/api/analytics/results").queryParam("company", slug).queryParam("days", days).build())
              .retrieve()
              .body(Map.class);
      return body == null ? Map.of() : body;
    } catch (RuntimeException error) {
      return Map.of();
    }
  }

  public Map<String, Object> placementCompare(
      String slug, int days, String from, String to, String campaign, String placement) {
    try {
      @SuppressWarnings("unchecked")
      Map<String, Object> body =
          http.get()
              .uri(
                  builder -> {
                    var uri =
                        builder
                            .path("/api/analytics/placements")
                            .queryParam("company", slug)
                            .queryParam("days", days);
                    if (from != null && !from.isBlank()) uri.queryParam("from", from);
                    if (to != null && !to.isBlank()) uri.queryParam("to", to);
                    if (campaign != null && !campaign.isBlank()) uri.queryParam("campaign", campaign);
                    if (placement != null && !placement.isBlank()) uri.queryParam("placement", placement);
                    return uri.build();
                  })
              .retrieve()
              .body(Map.class);
      return body == null ? Map.of() : body;
    } catch (RestClientResponseException error) {
      throw new BusinessService.ManageException("The activity report could not be loaded.");
    } catch (RuntimeException error) {
      throw new BusinessService.ManageException("The activity report could not be loaded.");
    }
  }

  public Map<String, Object> menuSample(String slug) {
    try {
      @SuppressWarnings("unchecked")
      Map<String, Object> body =
          http.get().uri("/api/analytics/menu-sample?company={c}", slug).retrieve().body(Map.class);
      return body == null ? Map.of() : body;
    } catch (RuntimeException error) {
      throw new BusinessService.ManageException("The menu sample could not be loaded.");
    }
  }

  public Map<String, Object> weekly(String slug) {
    try {
      @SuppressWarnings("unchecked")
      Map<String, Object> body =
          http.get().uri("/api/analytics/weekly?company={c}", slug).retrieve().body(Map.class);
      return body == null ? Map.of() : body;
    } catch (RuntimeException error) {
      throw new BusinessService.ManageException("The weekly report could not be loaded.");
    }
  }

  public Map<String, Object> privacyExport(String slug) {
    @SuppressWarnings("unchecked")
    Map<String, Object> body =
        http.get().uri("/internal/privacy/export?company={c}", slug).retrieve().body(Map.class);
    return body == null ? Map.of() : body;
  }

  public Map<String, Object> privacyPurge(String slug) {
    @SuppressWarnings("unchecked")
    Map<String, Object> body =
        http.post().uri("/internal/privacy/purge?company={c}", slug).retrieve().body(Map.class);
    return body == null ? Map.of() : body;
  }

  public List<Map<String, Object>> assistRequests(String slug) {
    try {
      List<Map<String, Object>> rows =
          http.get()
              .uri("/internal/assist/{slug}", slug)
              .retrieve()
              .body(new ParameterizedTypeReference<>() {});
      return rows == null ? List.of() : rows;
    } catch (RestClientResponseException error) {
      throw new BusinessService.ManageException("Requests could not be loaded.");
    } catch (RuntimeException error) {
      throw new BusinessService.ManageException("Requests could not be loaded.");
    }
  }

  public Map<String, Object> reviews(String slug) {
    try {
      @SuppressWarnings("unchecked")
      Map<String, Object> body =
          http.get()
              .uri(builder -> builder.path("/api/reviews").queryParam("company", slug).queryParam("days", 28).build())
              .retrieve()
              .body(Map.class);
      return body == null ? Map.of() : body;
    } catch (RuntimeException error) {
      return Map.of();
    }
  }

  public Map<String, Object> googleStatus(String slug) {
    @SuppressWarnings("unchecked")
    Map<String, Object> body =
        http.get().uri("/internal/google/status?company={c}", slug).retrieve().body(Map.class);
    return body == null ? Map.of() : body;
  }

  public Map<String, Object> googleConnect(
      String slug, String accountId, String locationId, String refreshToken, String accessToken, long expiresAt) {
    @SuppressWarnings("unchecked")
    Map<String, Object> body =
        http.post()
            .uri(
                builder ->
                    builder
                        .path("/internal/google/connect")
                        .queryParam("company", slug)
                        .queryParam("accountId", accountId)
                        .queryParam("locationId", locationId)
                        .queryParam("refreshToken", refreshToken)
                        .queryParam("accessToken", accessToken)
                        .queryParam("expiresAt", expiresAt)
                        .build())
            .retrieve()
            .body(Map.class);
    return body == null ? Map.of() : body;
  }

  public Map<String, Object> googleRevoke(String slug) {
    @SuppressWarnings("unchecked")
    Map<String, Object> body =
        http.post().uri("/internal/google/revoke?company={c}", slug).retrieve().body(Map.class);
    return body == null ? Map.of() : body;
  }

  public void delete(String slug) {
    try {
      http.delete().uri("/internal/companies/{slug}", slug).retrieve().toBodilessEntity();
    } catch (RestClientResponseException ignored) {
      // Compensation should not hide the original failure.
    }
  }

  public record CompanySummary(
      String slug, String name, String category, String timezone, boolean googleConnected) {}

  public record Registration(String slug, String name, String category, String timezone, String locale) {}

  public record Name(String name) {}
}
