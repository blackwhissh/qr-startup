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
  private final BrandRevisionRepository revisions;
  private final BrandDraftRepository drafts;
  private final JsonMapper mapper = JsonMapper.builder().build();

  public ProfileStore(
      BrandPublisher publisher,
      CompanyRepository companies,
      BrandDocumentRepository documents,
      BrandRevisionRepository revisions,
      BrandDraftRepository drafts) {
    this.publisher = publisher;
    this.companies = companies;
    this.documents = documents;
    this.revisions = revisions;
    this.drafts = drafts;
  }

  public BrandProfile load(String slug) {
    BrandDocument document =
        documents
            .findBySlug(slug)
            .orElseThrow(() -> new BusinessService.ManageException("This business has no page to edit yet."));
    try {
      String source =
          drafts.findBySlug(slug).map(BrandDraftRepository.Draft::documentJson).orElse(document.documentJson());
      String json = MenuIds.ensure(source);
      BrandProfile profile = mapper.readValue(publisher.editableProfileJson(json, slug), BrandProfile.class);
      return withRevision(profile, document.revision());
    } catch (IOException | RuntimeException error) {
      log.warn("Could not read brand {}", slug, error);
      throw new BusinessService.ManageException("The page file could not be read.");
    }
  }

  public String save(String slug, BrandProfile profile) {
    return save(slug, profile, "system");
  }

  public String save(String slug, BrandProfile profile, String editor) {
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

    String nextJson = apply(current, profile);
    drafts.deleteBySlug(slug);
    return commit(company, current, nextJson, editor, profile.name(), "Saved the details, but the public page was not rebuilt.");
  }

  public String saveDraft(String slug, BrandProfile profile, String editor) {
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
    String nextJson = apply(current, profile);
    // Keep the published revision. A draft must not look like a live save after restart.
    drafts.upsert(slug, nextJson, current.revision(), editor);
    return "";
  }

  public boolean hasDraft(String slug) {
    return drafts.findBySlug(slug).isPresent();
  }

  private String apply(BrandDocument current, BrandProfile profile) {
    try {
      String base =
          drafts.findBySlug(current.slug()).map(BrandDraftRepository.Draft::documentJson).orElse(current.documentJson());
      String editable = mapper.writeValueAsString(withoutRevision(profile));
      return MenuIds.ensure(publisher.applyProfileToDocument(base, current.slug(), editable));
    } catch (IOException | RuntimeException error) {
      log.warn("Could not update brand {}", current.slug(), error);
      throw new BusinessService.ManageException("The details could not be saved.");
    }
  }

  public String revert(String slug, long targetRevision, Long expectedRevision, String editor) {
    Company company =
        companies.findBySlug(slug).orElseThrow(() -> new BusinessService.ManageException("Unknown business."));
    BrandDocument current =
        documents
            .findBySlug(slug)
            .orElseThrow(() -> new BusinessService.ManageException("This business has no page to edit yet."));
    if (expectedRevision == null) {
      throw new ConflictException("Reload the form and try again. Another save may have changed this page.");
    }
    if (!expectedRevision.equals(current.revision())) {
      throw new ConflictException("Someone else saved this page first. Reload and try again.");
    }
    String snapshot =
        revisions
            .document(slug, targetRevision)
            .orElseThrow(() -> new BusinessService.ManageException("That earlier save is not in the menu history."));
    drafts.deleteBySlug(slug);
    String nextJson = MenuIds.ensure(snapshot);
    String name = company.name();
    try {
      BrandProfile restored = mapper.readValue(publisher.editableProfileJson(nextJson, slug), BrandProfile.class);
      if (restored.name() != null && !restored.name().isBlank()) name = restored.name();
    } catch (IOException | RuntimeException error) {
      log.warn("Could not read reverted brand {}", slug, error);
    }
    return commit(
        company,
        current,
        nextJson,
        editor,
        name,
        "Restored the earlier menu, but the public page was not rebuilt.");
  }

  public java.util.List<BrandRevisionRepository.RevisionSummary> history(String slug) {
    documents
        .findBySlug(slug)
        .orElseThrow(() -> new BusinessService.ManageException("This business has no page to edit yet."));
    return revisions.list(slug);
  }

  private String commit(
      Company company,
      BrandDocument current,
      String nextJson,
      String editor,
      String name,
      String publishFailure) {
    long nextRevision = current.revision() + 1;
    boolean updated = documents.updateDocument(current.slug(), nextJson, current.revision(), nextRevision);
    if (!updated) {
      throw new ConflictException("Someone else saved this page first. Reload and try again.");
    }
    revisions.record(current.slug(), nextRevision, nextJson, editor);
    if (name != null && !company.name().equals(name)) companies.rename(company.id(), name);

    String warning = publisher.publishDocument(current.slug(), nextJson, publishFailure);
    if (warning.isBlank()) {
      documents.markLive(current.slug(), nextRevision);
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
