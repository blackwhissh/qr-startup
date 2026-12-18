package qr.content;

import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
public class ProfileStore {
  private static final Logger log = LoggerFactory.getLogger(ProfileStore.class);
  private final BrandPublisher publisher;
  private final CompanyRepository companies;
  private final BrandDocumentRepository documents;
  private final JsonMapper mapper = JsonMapper.builder().build();

  public ProfileStore(
      BrandPublisher publisher, CompanyRepository companies, BrandDocumentRepository documents) {
    this.publisher = publisher;
    this.companies = companies;
    this.documents = documents;
  }

  public BrandProfile load(String slug) {
    BrandDocument document =
        documents
            .findBySlug(slug)
            .orElseThrow(() -> new BusinessService.ManageException("This business has no page to edit yet."));
    try {
      BrandProfile profile = mapper.readValue(publisher.editableProfileJson(document.documentJson(), slug), BrandProfile.class);
      return withRevision(profile, document.revision());
    } catch (IOException | RuntimeException error) {
      log.warn("Could not read brand {}", slug, error);
      throw new BusinessService.ManageException("The page file could not be read.");
    }
  }

  public String save(String slug, BrandProfile profile) {
    Company company =
        companies.findBySlug(slug).orElseThrow(() -> new BusinessService.ManageException("Unknown business."));
    BrandDocument current =
        documents
            .findBySlug(slug)
            .orElseThrow(() -> new BusinessService.ManageException("This business has no page to edit yet."));
    if (profile.revision() == null) {
      throw new ConflictException("Reload the form and try again. Another save may have changed this page.");
    }
    if (!profile.revision().equals(current.revision())) {
      throw new ConflictException("Someone else saved this page first. Reload and try again.");
    }

    String nextJson;
    try {
      String editable = mapper.writeValueAsString(withoutRevision(profile));
      nextJson = publisher.applyProfileToDocument(current.documentJson(), slug, editable);
    } catch (IOException | RuntimeException error) {
      log.warn("Could not update brand {}", slug, error);
      throw new BusinessService.ManageException("The details could not be saved.");
    }

    long nextRevision = current.revision() + 1;
    boolean updated = documents.updateDocument(slug, nextJson, current.revision(), nextRevision);
    if (!updated) {
      throw new ConflictException("Someone else saved this page first. Reload and try again.");
    }
    if (!company.name().equals(profile.name())) companies.rename(company.id(), profile.name());

    String warning =
        publisher.publishDocument(slug, nextJson, "Saved the details, but the public page was not rebuilt.");
    if (warning.isBlank()) {
      documents.markLive(slug, nextRevision);
    }
    return warning;
  }

  private static BrandProfile withRevision(BrandProfile profile, long revision) {
    return new BrandProfile(
        profile.name(),
        profile.description(),
        profile.about(),
        profile.street(),
        profile.postalCode(),
        profile.city(),
        profile.place(),
        profile.phone(),
        profile.hours(),
        profile.menus(),
        profile.groups(),
        profile.facts(),
        profile.links(),
        revision);
  }

  private static BrandProfile withoutRevision(BrandProfile profile) {
    return new BrandProfile(
        profile.name(),
        profile.description(),
        profile.about(),
        profile.street(),
        profile.postalCode(),
        profile.city(),
        profile.place(),
        profile.phone(),
        profile.hours(),
        profile.menus(),
        profile.groups(),
        profile.facts(),
        profile.links(),
        null);
  }
}
