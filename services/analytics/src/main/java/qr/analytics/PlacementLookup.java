package qr.analytics;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class PlacementLookup {
  private final RestClient http;

  public PlacementLookup(@Value("${content.base-url}") String baseUrl, @Value("${internal.token}") String token) {
    this.http = RestClient.builder().baseUrl(baseUrl).defaultHeader("X-Internal-Token", token).build();
  }

  public List<Placement> list(String slug) {
    try {
      Placement[] rows =
          http.get().uri("/internal/placements/{slug}", slug).retrieve().body(Placement[].class);
      return rows == null ? List.of() : List.of(rows);
    } catch (RuntimeException error) {
      return List.of();
    }
  }

  public Snapshot find(String brand, String placementId) {
    if (placementId == null || placementId.isBlank()) {
      return Snapshot.legacy();
    }
    try {
      Placement row =
          http.get().uri("/internal/placement-codes/{id}", placementId).retrieve().body(Placement.class);
      if (row == null || row.companySlug() == null || !brand.equals(row.companySlug())) {
        return Snapshot.unknown(placementId);
      }
      return new Snapshot(
          "known",
          row.revision(),
          row.label() == null ? "" : row.label(),
          row.campaign() == null ? "" : row.campaign(),
          row.destination() == null ? "" : row.destination());
    } catch (RestClientResponseException error) {
      return Snapshot.unknown(placementId);
    } catch (RuntimeException error) {
      return Snapshot.unknown(placementId);
    }
  }

  public record Snapshot(String state, int revision, String label, String campaign, String destination) {
    static Snapshot legacy() {
      return new Snapshot("legacy", 0, "", "", "");
    }

    static Snapshot unknown(String placementId) {
      return new Snapshot("unknown", 0, "", "", "");
    }
  }

  public record Placement(
      String id,
      String companySlug,
      String locationSlug,
      String campaign,
      String label,
      String destination,
      boolean paused,
      int revision) {}
}
