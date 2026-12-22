package qr.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** QR-28: a draft price stays off the public pages until publish. */
class MenuDraftPublishTest {
  @TempDir Path temp;
  private Path publishDir;
  private BrandDocumentRepository documents;
  private BrandPublisher publisher;
  private ProfileStore profiles;

  @BeforeEach
  void setUp() throws Exception {
    Path pageDir = resolvePageDir();
    publishDir = temp.resolve("publish");
    Files.createDirectories(publishDir);
    DriverManagerDataSource ds =
        new DriverManagerDataSource(
            "jdbc:h2:mem:menu-draft-" + System.nanoTime() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
            "sa",
            "");
    JdbcTemplate jdbc = new JdbcTemplate(ds);
    new SchemaMigrator(jdbc).upgradeSchema();
    CompanyRepository companies = new CompanyRepository(jdbc);
    documents = new BrandDocumentRepository(jdbc);
    BrandRevisionRepository revisions = new BrandRevisionRepository(jdbc);
    publisher = new BrandPublisher(pageDir.toString(), publishDir.toString());
    profiles =
        new ProfileStore(publisher, companies, documents, revisions, new BrandDraftRepository(jdbc));
    companies.upsertSeed("cafe", "Linden Café", "cafe", "Europe/Berlin", "de");
    BrandImport brandImport = new BrandImport(companies, documents, publisher);
    assertTrue(brandImport.importMissing().contains("cafe"));
    new MenuLedgerBootstrap(companies, documents, revisions, publisher).backfill();
  }

  @Test
  void draftPriceStaysPrivateUntilPublish() throws Exception {
    BrandProfile start = profiles.load("cafe");
    String livePrice = espresso(start);
    String warning = profiles.saveDraft("cafe", withEspresso(start, "4,10 €"), "owner@example.test");
    assertTrue(warning == null || warning.isBlank(), warning);

    BrandProfile draft = profiles.load("cafe");
    assertEquals("4,10 €", espresso(draft));
    assertEquals(livePrice, espresso(profiles.loadPublished("cafe")));
    assertTrue(profiles.hasDraft("cafe"));
    assertEquals(start.revision(), documents.findBySlug("cafe").orElseThrow().revision());
    assertLivePrice(livePrice);
    assertFalse(liveHtml().contains("4,10 €"));

    String published = profiles.save("cafe", draft, "owner@example.test");
    assertTrue(published == null || published.isBlank(), published);
    assertFalse(profiles.hasDraft("cafe"));
    assertEquals("4,10 €", espresso(profiles.load("cafe")));
    assertLivePrice("4,10 €");
    assertEquals(start.revision() + 1, documents.findBySlug("cafe").orElseThrow().revision());
  }

  @Test
  void priceSaveKeepsBlankLindenCity() throws Exception {
    BrandProfile start = profiles.load("cafe");
    assertTrue(start.city() == null || start.city().isBlank(), "Linden seed should omit city");
    String warning = profiles.saveDraft("cafe", withEspressoKeepingCity(start, "3,10 €"), "owner@example.test");
    assertTrue(warning == null || warning.isBlank(), warning);
    BrandProfile draft = profiles.load("cafe");
    assertEquals("3,10 €", espresso(draft));
    assertTrue(draft.city() == null || draft.city().isBlank());
    assertLivePrice(espresso(start));

    String published = profiles.save("cafe", draft, "owner@example.test");
    assertTrue(published == null || published.isBlank(), published);
    assertEquals("3,10 €", espresso(profiles.load("cafe")));
    assertLivePrice("3,10 €");
  }

  private void assertLivePrice(String price) throws Exception {
    assertTrue(liveHtml().contains(price), "public page missing " + price);
    Path en = publisher.livePlacesRoot().resolve("cafe").resolve("en").resolve("index.html");
    assertTrue(Files.readString(en, StandardCharsets.UTF_8).contains(price), "EN page missing " + price);
  }

  private String liveHtml() throws Exception {
    return Files.readString(
        publisher.livePlacesRoot().resolve("cafe").resolve("index.html"), StandardCharsets.UTF_8);
  }

  private static String espresso(BrandProfile profile) {
    for (BrandProfile.MenuGroup group : profile.groups()) {
      for (BrandProfile.Dish item : group.items()) {
        if ("espresso".equals(item.id())) return item.price();
      }
    }
    return "";
  }

  private static BrandProfile withEspressoKeepingCity(BrandProfile profile, String price) {
    return withEspresso(profile, price, profile.city());
  }

  private static BrandProfile withEspresso(BrandProfile profile, String price) {
    String city =
        profile.city() == null || profile.city().isBlank()
            ? (profile.place() == null || profile.place().isBlank() ? "Siegen" : profile.place())
            : profile.city();
    return withEspresso(profile, price, city);
  }

  private static BrandProfile withEspresso(BrandProfile profile, String price, String city) {
    List<BrandProfile.MenuGroup> groups =
        profile.groups().stream()
            .map(
                group ->
                    new BrandProfile.MenuGroup(
                        group.id(),
                        group.title(),
                        group.note(),
                        group.items().stream()
                            .map(
                                item ->
                                    "espresso".equals(item.id())
                                        ? new BrandProfile.Dish(item.id(), item.name(), item.detail(), price)
                                        : item)
                            .toList()))
            .toList();
    return new BrandProfile(
        profile.name(),
        profile.description(),
        profile.about(),
        profile.street(),
        profile.postalCode(),
        city,
        profile.place(),
        profile.phone(),
        profile.hours(),
        profile.menus(),
        groups,
        profile.facts(),
        profile.links(),
        profile.revision());
  }

  private static Path resolvePageDir() {
    Path cwd = Path.of("").toAbsolutePath().normalize();
    for (Path cursor = cwd; cursor != null; cursor = cursor.getParent()) {
      Path candidate = cursor.resolve("page");
      if (Files.isDirectory(candidate.resolve("brands"))
          && Files.isRegularFile(candidate.resolve("build-places.mjs"))) {
        return candidate;
      }
    }
    throw new IllegalStateException("Could not locate page/ from " + cwd);
  }
}
