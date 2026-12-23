package qr.desk;

import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class CatalogClient {
  private final RestClient http;

  public CatalogClient(@Value("${content.base-url}") String baseUrl, @Value("${internal.token}") String token) {
    this.http = RestClient.builder().baseUrl(baseUrl).defaultHeader("X-Internal-Token", token).build();
  }

  public List<Company> list() {
    List<Company> rows = http.get().uri("/internal/companies").retrieve().body(new ParameterizedTypeReference<>() {});
    return rows == null ? List.of() : rows;
  }

  public Optional<Company> findBySlug(String slug) {
    try {
      Company company = http.get().uri("/internal/companies/{slug}", slug).retrieve().body(Company.class);
      return Optional.ofNullable(company);
    } catch (RestClientResponseException error) {
      if (error.getStatusCode().value() == 404) return Optional.empty();
      throw failure(error);
    }
  }

  public Created create(BusinessService.Draft draft) {
    try {
      Created created =
          http.post()
              .uri("/internal/companies")
              .contentType(MediaType.APPLICATION_JSON)
              .body(
                  new PlaceDraft(
                      draft.name(),
                      draft.kindId(),
                      draft.city(),
                      draft.street(),
                      draft.phone(),
                      draft.description(),
                      draft.requestKey()))
              .retrieve()
              .body(Created.class);
      if (created == null || created.slug() == null) throw new BusinessService.ManageException("The business could not be saved.");
      return created;
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public BrandProfile profile(String slug) {
    try {
      BrandProfile profile = http.get().uri("/internal/profiles/{slug}", slug).retrieve().body(BrandProfile.class);
      if (profile == null) throw new BusinessService.ManageException("The page file could not be read.");
      return profile;
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public BrandProfile publishedProfile(String slug) {
    try {
      BrandProfile profile =
          http.get().uri("/internal/profiles/{slug}/published", slug).retrieve().body(BrandProfile.class);
      if (profile == null) throw new BusinessService.ManageException("The page file could not be read.");
      return profile;
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public String saveProfile(String slug, BrandProfile profile) {
    return saveProfile(slug, profile, "system");
  }

  public String saveProfile(String slug, BrandProfile profile, String editor) {
    try {
      Warning warning =
          http.put()
              .uri("/internal/profiles/{slug}", slug)
              .contentType(MediaType.APPLICATION_JSON)
              .header("X-Editor", editor == null || editor.isBlank() ? "system" : editor)
              .body(profile)
              .retrieve()
              .body(Warning.class);
      return warning == null || warning.warning() == null ? "" : warning.warning();
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public List<RevisionSummary> revisions(String slug) {
    try {
      List<RevisionSummary> rows =
          http.get()
              .uri("/internal/profiles/{slug}/revisions", slug)
              .retrieve()
              .body(new ParameterizedTypeReference<>() {});
      return rows == null ? List.of() : rows;
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public java.util.List<MenuItem> liveMenu(String slug) {
    try {
      java.util.List<MenuItem> rows =
          http.get()
              .uri("/internal/profiles/{slug}/menu", slug)
              .retrieve()
              .body(new ParameterizedTypeReference<>() {});
      return rows == null ? java.util.List.of() : rows;
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public java.util.List<PassportItem> passport(String slug) {
    try {
      java.util.List<PassportItem> rows =
          http.get()
              .uri("/internal/profiles/{slug}/passport", slug)
              .retrieve()
              .body(new ParameterizedTypeReference<>() {});
      return rows == null ? java.util.List.of() : rows;
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public String savePassport(
      String slug,
      String itemId,
      String englishName,
      boolean approved,
      String gluten,
      String supplier,
      String place,
      boolean originApproved,
      String expires,
      String editor) {
    try {
      Warning warning =
          http.post()
              .uri("/internal/profiles/{slug}/passport", slug)
              .contentType(MediaType.APPLICATION_JSON)
              .header("X-Editor", editor == null || editor.isBlank() ? "system" : editor)
              .body(new PassportRequest(itemId, englishName, approved, gluten, supplier, place, originApproved, expires))
              .retrieve()
              .body(Warning.class);
      return warning == null || warning.warning() == null ? "" : warning.warning();
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public record PassportItem(
      String id,
      String name,
      String englishName,
      boolean approved,
      String gluten,
      String supplier,
      String place,
      boolean originApproved,
      String expires) {}

  public record PassportRequest(
      String itemId,
      String englishName,
      boolean approved,
      String gluten,
      String supplier,
      String place,
      boolean originApproved,
      String expires) {}

  public String setAvailability(String slug, String itemId, boolean available, String editor) {
    try {
      Warning warning =
          http.post()
              .uri("/internal/profiles/{slug}/availability", slug)
              .contentType(MediaType.APPLICATION_JSON)
              .header("X-Editor", editor == null || editor.isBlank() ? "system" : editor)
              .body(new AvailabilityRequest(itemId, available))
              .retrieve()
              .body(Warning.class);
      return warning == null || warning.warning() == null ? "" : warning.warning();
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public record MenuItem(String id, String name, boolean available) {}

  public record AvailabilityRequest(String itemId, boolean available) {}

  public String saveDraft(String slug, BrandProfile profile, String editor) {
    try {
      Warning warning =
          http.put()
              .uri("/internal/profiles/{slug}/draft", slug)
              .contentType(MediaType.APPLICATION_JSON)
              .header("X-Editor", editor == null || editor.isBlank() ? "system" : editor)
              .body(profile)
              .retrieve()
              .body(Warning.class);
      return warning == null || warning.warning() == null ? "" : warning.warning();
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public boolean hasDraft(String slug) {
    try {
      DraftStatus status =
          http.get().uri("/internal/profiles/{slug}/draft", slug).retrieve().body(DraftStatus.class);
      return status != null && status.draft();
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public String revertProfile(String slug, long revision, Long expectedRevision, String editor) {
    try {
      Warning warning =
          http.post()
              .uri("/internal/profiles/{slug}/revert", slug)
              .contentType(MediaType.APPLICATION_JSON)
              .header("X-Editor", editor == null || editor.isBlank() ? "system" : editor)
              .body(new RevertRequest(revision, expectedRevision))
              .retrieve()
              .body(Warning.class);
      return warning == null || warning.warning() == null ? "" : warning.warning();
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public List<Placement> placements(String slug) {
    try {
      List<Placement> rows =
          http.get()
              .uri("/internal/placements/{slug}", slug)
              .retrieve()
              .body(new ParameterizedTypeReference<>() {});
      return rows == null ? List.of() : rows;
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public Placement createPlacement(String slug, String kind, String campaign, String label) {
    try {
      Placement created =
          http.post()
              .uri("/internal/placements/{slug}", slug)
              .contentType(MediaType.APPLICATION_JSON)
              .body(new PlacementCreate(kind, campaign, label))
              .retrieve()
              .body(Placement.class);
      if (created == null || created.id() == null) {
        throw new BusinessService.ManageException("The code could not be saved.");
      }
      return created;
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public Placement reassignPlacement(String slug, String id, String kind, String campaign, String label) {
    try {
      Placement updated =
          http.post()
              .uri("/internal/placements/{slug}/{id}/reassign", slug, id)
              .contentType(MediaType.APPLICATION_JSON)
              .body(new PlacementCreate(kind, campaign, label))
              .retrieve()
              .body(Placement.class);
      if (updated == null || updated.id() == null) {
        throw new BusinessService.ManageException("The code could not be reassigned.");
      }
      return updated;
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public void pausePlacement(String slug, String id, boolean paused) {
    try {
      http.post()
          .uri("/internal/placements/{slug}/{id}/pause", slug, id)
          .contentType(MediaType.APPLICATION_JSON)
          .body(new PlacementPause(paused))
          .retrieve()
          .toBodilessEntity();
    } catch (RestClientResponseException error) {
      throw failure(error);
    }
  }

  public void delete(String slug) {
    try {
      http.delete().uri("/internal/companies/{slug}", slug).retrieve().toBodilessEntity();
    } catch (RestClientResponseException ignored) {
      // Compensation should not hide the original failure.
    }
  }

  private static BusinessService.ManageException failure(RestClientResponseException error) {
    int status = error.getStatusCode().value();
    if (status == 400 || status == 409) {
      Warning warning = error.getResponseBodyAs(Warning.class);
      if (warning != null && warning.warning() != null && !warning.warning().isBlank()) {
        return new BusinessService.ManageException(warning.warning());
      }
    }
    return new BusinessService.ManageException("The page service could not complete that request.");
  }

  public record Created(String slug, String name, String category, String timezone, String locale, String warning) {}

  public record Warning(String warning) {}

  public record RevisionSummary(long revision, String editor, String createdAt) {}

  public record RevertRequest(long revision, Long expectedRevision) {}

  public record DraftStatus(boolean draft) {}

  public record Placement(
      String id,
      String companySlug,
      String locationSlug,
      String campaign,
      String label,
      String destination,
      boolean paused,
      int revision) {}

  public record PlacementCreate(String kind, String campaign, String label) {}

  public record PlacementPause(boolean paused) {}

  public record PlaceDraft(
      String name,
      String kindId,
      String city,
      String street,
      String phone,
      String description,
      String requestKey) {}
}
