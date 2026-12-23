package qr.content;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
    return readProfile(slug, true);
  }

  /** Published menu only. A private price draft must not change recipe margins. */
  public BrandProfile loadPublished(String slug) {
    return readProfile(slug, false);
  }

  private BrandProfile readProfile(String slug, boolean includeDraft) {
    BrandDocument document =
        documents
            .findBySlug(slug)
            .orElseThrow(() -> new BusinessService.ManageException("This business has no page to edit yet."));
    try {
      String source =
          includeDraft
              ? drafts.findBySlug(slug).map(BrandDraftRepository.Draft::documentJson).orElse(document.documentJson())
              : document.documentJson();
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

    String nextJson = carryAvailability(current.documentJson(), apply(current, profile));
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
    String nextJson = carryAvailability(current.documentJson(), apply(current, profile));
    // Keep the published revision. A draft must not look like a live save after restart.
    drafts.upsert(slug, nextJson, current.revision(), editor);
    return "";
  }

  public boolean hasDraft(String slug) {
    return drafts.findBySlug(slug).isPresent();
  }

  /** Published document only. Assist uses live hours, not an unpublished draft. */
  public String liveDocument(String slug) {
    return documents
        .findBySlug(slug)
        .orElseThrow(() -> new BusinessService.ManageException("This business has no page to edit yet."))
        .documentJson();
  }

  public List<MenuItem> liveMenu(String slug) {
    BrandDocument document =
        documents
            .findBySlug(slug)
            .orElseThrow(() -> new BusinessService.ManageException("This business has no page to edit yet."));
    try {
      return readMenu(MenuIds.ensure(document.documentJson()));
    } catch (IOException | RuntimeException error) {
      log.warn("Could not read live menu {}", slug, error);
      throw new BusinessService.ManageException("The page file could not be read.");
    }
  }

  public List<PassportItem> passport(String slug) {
    BrandDocument current =
        documents
            .findBySlug(slug)
            .orElseThrow(() -> new BusinessService.ManageException("This business has no page to edit yet."));
    try {
      return readPassport(current.documentJson());
    } catch (IOException | RuntimeException error) {
      throw new BusinessService.ManageException("The page file could not be read.");
    }
  }

  public String savePassport(
      String slug, String itemId, String englishName, boolean approved, String gluten, String editor) {
    return savePassport(slug, itemId, englishName, approved, gluten, "", "", false, "", editor);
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
    Company company =
        companies.findBySlug(slug).orElseThrow(() -> new BusinessService.ManageException("Unknown business."));
    BrandDocument current =
        documents
            .findBySlug(slug)
            .orElseThrow(() -> new BusinessService.ManageException("This business has no page to edit yet."));
    String chosen = itemId == null ? "" : itemId.trim();
    if (!chosen.matches("[a-z0-9-]{1,40}")) {
      throw new BusinessService.ManageException("Choose a menu item.");
    }
    String state = gluten == null ? "unknown" : gluten.trim();
    if (!state.equals("contains") && !state.equals("absent") && !state.equals("unknown")) {
      throw new BusinessService.ManageException("Choose contains, confirmed absent, or not confirmed.");
    }
    String originSupplier = cleanClaim(supplier);
    String originPlace = cleanClaim(place);
    String originExpires = expires == null ? "" : expires.trim();
    if (!originSupplier.isEmpty() || !originPlace.isEmpty() || originApproved || !originExpires.isEmpty()) {
      if (originSupplier.isEmpty() && originPlace.isEmpty()) {
        throw new BusinessService.ManageException("Add a supplier or a place for the origin claim.");
      }
      if (!originExpires.matches("\\d{4}-\\d{2}-\\d{2}")) {
        throw new BusinessService.ManageException("Use an expiry date as YYYY-MM-DD.");
      }
    }
    try {
      String nextJson =
          writePassport(
              MenuIds.ensure(current.documentJson()),
              chosen,
              englishName,
              approved,
              state,
              originSupplier,
              originPlace,
              originApproved,
              originExpires);
      return commit(company, current, nextJson, editor, company.name(), "Saved the dish details, but the public page was not rebuilt.");
    } catch (BusinessService.ManageException error) {
      throw error;
    } catch (IOException | RuntimeException error) {
      throw new BusinessService.ManageException("The dish details could not be saved.");
    }
  }

  private static String cleanClaim(String value) {
    String text = value == null ? "" : value.trim();
    if (text.length() > 80) {
      throw new BusinessService.ManageException("Keep the supplier and place under 80 characters.");
    }
    return text;
  }

  /** Sold-out changes publish immediately and do not publish an unpublished price draft. */
  public String setAvailability(String slug, String itemId, boolean available, String editor) {
    Company company =
        companies.findBySlug(slug).orElseThrow(() -> new BusinessService.ManageException("Unknown business."));
    BrandDocument current =
        documents
            .findBySlug(slug)
            .orElseThrow(() -> new BusinessService.ManageException("This business has no page to edit yet."));
    String chosen = itemId == null ? "" : itemId.trim();
    if (!chosen.matches("[a-z0-9-]{1,40}")) {
      throw new BusinessService.ManageException("Choose a menu item.");
    }
    try {
      String live = MenuIds.ensure(current.documentJson());
      if (!markAvailable(live, chosen, available).changed()) {
        if (!hasItem(live, chosen)) throw new BusinessService.ManageException("That item is not on this menu.");
        return "";
      }
      String nextJson = markAvailable(live, chosen, available).json();
      String warning =
          commit(company, current, nextJson, editor, company.name(), "Saved availability, but the public page was not rebuilt.");
      drafts
          .findBySlug(slug)
          .ifPresent(
              draft -> {
                try {
                  String updated = markAvailable(MenuIds.ensure(draft.documentJson()), chosen, available).json();
                  drafts.upsert(slug, updated, draft.revision(), editor);
                } catch (IOException | RuntimeException error) {
                  log.warn("Could not update draft availability {}", slug, error);
                }
              });
      return warning;
    } catch (BusinessService.ManageException error) {
      throw error;
    } catch (IOException | RuntimeException error) {
      log.warn("Could not change availability {}", slug, error);
      throw new BusinessService.ManageException("Availability could not be saved.");
    }
  }

  public record MenuItem(String id, String name, boolean available) {}

  private record Marked(String json, boolean changed) {}

  private String carryAvailability(String liveJson, String nextJson) {
    try {
      Map<String, Boolean> flags = availability(MenuIds.ensure(liveJson));
      @SuppressWarnings("unchecked")
      Map<String, Object> brand = mapper.readValue(nextJson, Map.class);
      applyFlags(brand, flags);
      return mapper.writeValueAsString(brand);
    } catch (IOException | RuntimeException error) {
      log.warn("Could not keep sold-out flags", error);
      return nextJson;
    }
  }

  private Marked markAvailable(String json, String itemId, boolean available) throws IOException {
    @SuppressWarnings("unchecked")
    Map<String, Object> brand = mapper.readValue(json, Map.class);
    boolean found = false;
    boolean changed = false;
    Object groupsRaw = brand.get("menuGroups");
    if (groupsRaw instanceof List<?> groups) {
      for (Object groupRow : groups) {
        if (!(groupRow instanceof Map<?, ?> group)) continue;
        Object itemsRaw = group.get("items");
        if (!(itemsRaw instanceof List<?> items)) continue;
        for (Object itemRow : items) {
          if (!(itemRow instanceof Map<?, ?> raw)) continue;
          @SuppressWarnings("unchecked")
          Map<String, Object> item = (Map<String, Object>) raw;
          if (!itemId.equals(String.valueOf(item.get("id")))) continue;
          found = true;
          boolean current = !Boolean.FALSE.equals(item.get("available"));
          if (current != available) {
            item.put("available", available);
            changed = true;
          }
        }
      }
    }
    if (!found) return new Marked(json, false);
    return new Marked(mapper.writeValueAsString(brand), changed);
  }

  private List<PassportItem> readPassport(String json) throws IOException {
    @SuppressWarnings("unchecked")
    Map<String, Object> brand = mapper.readValue(json, Map.class);
    List<PassportItem> items = new ArrayList<>();
    Object groupsRaw = brand.get("menuGroups");
    if (!(groupsRaw instanceof List<?> groups)) return items;
    for (Object groupRow : groups) {
      if (!(groupRow instanceof Map<?, ?> group)) continue;
      Object itemsRaw = group.get("items");
      if (!(itemsRaw instanceof List<?> rows)) continue;
      for (Object itemRow : rows) {
        if (!(itemRow instanceof Map<?, ?> item)) continue;
        String id = item.get("id") == null ? "" : String.valueOf(item.get("id"));
        String name = item.get("name") == null ? "" : String.valueOf(item.get("name"));
        String english = "";
        boolean approved = false;
        String gluten = "unknown";
        String supplier = "";
        String place = "";
        boolean originApproved = false;
        String expires = "";
        if (item.get("passport") instanceof Map<?, ?> passport) {
          if (passport.get("translations") instanceof Map<?, ?> translations
              && translations.get("en") instanceof Map<?, ?> en) {
            english = en.get("name") == null ? "" : String.valueOf(en.get("name"));
            approved = Boolean.TRUE.equals(en.get("approved"));
          }
          if (passport.get("allergens") instanceof Map<?, ?> allergens && allergens.get("gluten") != null) {
            gluten = String.valueOf(allergens.get("gluten"));
          }
          if (passport.get("origin") instanceof Map<?, ?> origin) {
            supplier = origin.get("supplier") == null ? "" : String.valueOf(origin.get("supplier"));
            place = origin.get("place") == null ? "" : String.valueOf(origin.get("place"));
            originApproved = Boolean.TRUE.equals(origin.get("approved"));
            expires = origin.get("expires") == null ? "" : String.valueOf(origin.get("expires"));
          }
        }
        items.add(new PassportItem(id, name, english, approved, gluten, supplier, place, originApproved, expires));
      }
    }
    return items;
  }

  private String writePassport(
      String json,
      String itemId,
      String englishName,
      boolean approved,
      String gluten,
      String supplier,
      String place,
      boolean originApproved,
      String expires)
      throws IOException {
    @SuppressWarnings("unchecked")
    Map<String, Object> brand = mapper.readValue(json, Map.class);
    boolean found = false;
    Object groupsRaw = brand.get("menuGroups");
    if (groupsRaw instanceof List<?> groups) {
      for (Object groupRow : groups) {
        if (!(groupRow instanceof Map<?, ?> group)) continue;
        Object itemsRaw = group.get("items");
        if (!(itemsRaw instanceof List<?> rows)) continue;
        for (Object itemRow : rows) {
          if (!(itemRow instanceof Map<?, ?> raw)) continue;
          @SuppressWarnings("unchecked")
          Map<String, Object> item = (Map<String, Object>) raw;
          if (!itemId.equals(String.valueOf(item.get("id")))) continue;
          found = true;
          @SuppressWarnings("unchecked")
          Map<String, Object> passport =
              item.get("passport") instanceof Map<?, ?> existing
                  ? (Map<String, Object>) existing
                  : new java.util.LinkedHashMap<>();
          Map<String, Object> translations = new java.util.LinkedHashMap<>();
          Map<String, Object> english = new java.util.LinkedHashMap<>();
          english.put("name", englishName == null ? "" : englishName.trim());
          english.put("approved", approved);
          translations.put("en", english);
          passport.put("translations", translations);
          Map<String, Object> allergens = new java.util.LinkedHashMap<>();
          if (passport.get("allergens") instanceof Map<?, ?> existingAllergens) {
            existingAllergens.forEach((key, value) -> allergens.put(String.valueOf(key), value));
          }
          allergens.put("gluten", gluten);
          passport.put("allergens", allergens);
          if (supplier.isEmpty() && place.isEmpty()) {
            passport.remove("origin");
          } else {
            Map<String, Object> origin = new java.util.LinkedHashMap<>();
            origin.put("supplier", supplier);
            origin.put("place", place);
            origin.put("approved", originApproved);
            origin.put("expires", expires);
            passport.put("origin", origin);
          }
          item.put("passport", passport);
        }
      }
    }
    if (!found) throw new BusinessService.ManageException("That item is not on this menu.");
    return mapper.writeValueAsString(brand);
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

  private boolean hasItem(String json, String itemId) throws IOException {
    return readMenu(json).stream().anyMatch(item -> itemId.equals(item.id()));
  }

  private List<MenuItem> readMenu(String json) throws IOException {
    @SuppressWarnings("unchecked")
    Map<String, Object> brand = mapper.readValue(json, Map.class);
    List<MenuItem> items = new ArrayList<>();
    Object groupsRaw = brand.get("menuGroups");
    if (!(groupsRaw instanceof List<?> groups)) return items;
    for (Object groupRow : groups) {
      if (!(groupRow instanceof Map<?, ?> group)) continue;
      Object itemsRaw = group.get("items");
      if (!(itemsRaw instanceof List<?> rows)) continue;
      for (Object itemRow : rows) {
        if (!(itemRow instanceof Map<?, ?> item)) continue;
        String id = item.get("id") == null ? "" : String.valueOf(item.get("id"));
        String name = item.get("name") == null ? "" : String.valueOf(item.get("name"));
        if (id.isBlank() || name.isBlank()) continue;
        items.add(new MenuItem(id, name, !Boolean.FALSE.equals(item.get("available"))));
      }
    }
    return items;
  }

  private Map<String, Boolean> availability(String json) throws IOException {
    Map<String, Boolean> flags = new java.util.LinkedHashMap<>();
    for (MenuItem item : readMenu(json)) flags.put(item.id(), item.available());
    return flags;
  }

  @SuppressWarnings("unchecked")
  private static void applyFlags(Map<String, Object> brand, Map<String, Boolean> flags) {
    Object groupsRaw = brand.get("menuGroups");
    if (!(groupsRaw instanceof List<?> groups)) return;
    for (Object groupRow : groups) {
      if (!(groupRow instanceof Map<?, ?> group)) continue;
      Object itemsRaw = group.get("items");
      if (!(itemsRaw instanceof List<?> rows)) continue;
      for (Object itemRow : rows) {
        if (!(itemRow instanceof Map<?, ?> raw)) continue;
        Map<String, Object> item = (Map<String, Object>) raw;
        String id = item.get("id") == null ? "" : String.valueOf(item.get("id"));
        if (flags.containsKey(id)) item.put("available", flags.get(id));
      }
    }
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
