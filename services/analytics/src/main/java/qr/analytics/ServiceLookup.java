package qr.analytics;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class ServiceLookup {
  private final RestClient http;

  public ServiceLookup(
      @Value("${content.base-url}") String baseUrl, @Value("${internal.token}") String token) {
    this.http = RestClient.builder().baseUrl(baseUrl).defaultHeader("X-Internal-Token", token).build();
  }

  public Status find(String brand, String placementId) {
    try {
      Status status =
          http.get()
              .uri(
                  builder ->
                      builder
                          .path("/internal/service/{slug}")
                          .queryParam("placement", placementId == null ? "" : placementId)
                          .build(brand))
              .retrieve()
              .body(Status.class);
      return status == null ? Status.unavailable() : status;
    } catch (RestClientResponseException error) {
      return Status.unavailable();
    } catch (RuntimeException error) {
      return Status.unavailable();
    }
  }

  public record Status(boolean table, boolean paused, boolean open, String fallback, String phone) {
    static Status unavailable() {
      return new Status(false, false, false, "Service is closed. Please come back during opening hours.", "");
    }
  }
}
