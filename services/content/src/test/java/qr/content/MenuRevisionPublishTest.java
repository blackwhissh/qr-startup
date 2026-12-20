package qr.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * QR-17 acceptance: failed render keeps last good routes, concurrent saves conflict, redeploy
 * preserves a SQL-backed price change.
 */
class MenuRevisionPublishTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @TempDir Path temp;
  private Path pageDir;
  private Path publishDir;
  private JdbcTemplate jdbc;
  private BrandDocumentRepository documents;
  private CompanyRepository companies;
  private BrandPublisher publisher;
  private ProfileStore profiles;
  private BrandImport brandImport;

  @BeforeEach
  void setUp() throws Exception {
    pageDir = resolvePageDir();
    assertTrue(Files.isDirectory(pageDir.resolve("brands")), "missing page/brands at " + pageDir);
    publishDir = temp.resolve("publish");
    Files.createDirectories(publishDir);

    DriverManagerDataSource ds =
        new DriverManagerDataSource(
            "jdbc:h2:mem:menu-rev-" + System.nanoTime() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
            "sa",
            "");
    jdbc = new JdbcTemplate(ds);
    new SchemaMigrator(jdbc).upgradeSchema();
    companies = new CompanyRepository(jdbc);
    documents = new BrandDocumentRepository(jdbc);
    publisher = new BrandPublisher(pageDir.toString(), publishDir.toString());
    BrandRevisionRepository revisions = new BrandRevisionRepository(jdbc);
    profiles = new ProfileStore(publisher, companies, documents, revisions, new BrandDraftRepository(jdbc));
    brandImport = new BrandImport(companies, documents, publisher);

    companies.upsertSeed("cafe", "Linden Café", "cafe", "Europe/Berlin", "de");
    List<String> imported = brandImport.importMissing();
    assertTrue(imported.contains("cafe"));
  }

  @AfterEach
  void tearDown() throws Exception {
    if (Files.exists(publishDir)) {
      try (Stream<Path> walk = Files.walk(publishDir)) {
        walk.sorted(Comparator.reverseOrder()).forEach(path -> {
          try {
            Files.deleteIfExists(path);
          } catch (Exception ignored) {
            // temp dir cleanup is best-effort
          }
        });
      }
    }
  }

  @Test
  void failedRenderLeavesBothRoutesOnLastGoodRevision() throws Exception {
    BrandDocument live = documents.findBySlug("cafe").orElseThrow();
    String goodPrice = firstEspressoPrice(live.documentJson());
    assertFalse(goodPrice.isBlank());
    assertLiveContains(goodPrice);
    assertEnglishLiveContains(goodPrice);

    // Invalid brand JS so build-places exits non-zero; live routes must stay on the last good revision.
    String broken = "{not-valid-json";
    String warning = publisher.publishDocument("cafe", broken, "publish failed");
    assertEquals("publish failed", warning);

    assertLiveContains(goodPrice);
    assertEnglishLiveContains(goodPrice);
    assertEquals(live.liveRevision(), documents.findBySlug("cafe").orElseThrow().liveRevision());
  }

  @Test
  void concurrentSavesSurfaceConflict() throws Exception {
    BrandProfile first = profiles.load("cafe");
    BrandProfile second = profiles.load("cafe");
    assertEquals(first.revision(), second.revision());

    BrandProfile changed = withEspressoPrice(first, "3,10 €");
    String warning = profiles.save("cafe", changed);
    assertTrue(warning == null || warning.isBlank(), warning);

    BrandProfile stale = withEspressoPrice(second, "9,99 €");
    ConflictException conflict = assertThrows(ConflictException.class, () -> profiles.save("cafe", stale));
    assertTrue(conflict.getMessage().toLowerCase().contains("reload")
        || conflict.getMessage().toLowerCase().contains("someone else"));

    assertEquals("3,10 €", firstEspressoPrice(documents.findBySlug("cafe").orElseThrow().documentJson()));
    assertLiveContains("3,10 €");
  }

  @Test
  void redeployPreservesPriceChange() throws Exception {
    BrandProfile profile = withEspressoPrice(profiles.load("cafe"), "3,40 €");
    String warning = profiles.save("cafe", profile);
    assertTrue(warning == null || warning.isBlank(), warning);
    assertLiveContains("3,40 €");
    assertEnglishLiveContains("3,40 €");

    // Simulate release wiping derived guest HTML while SQL (SoR) keeps the price.
    deleteTree(publisher.livePlacesRoot().resolve("cafe"));
    assertFalse(Files.exists(publisher.livePlacesRoot().resolve("cafe").resolve("index.html")));

    // Re-import must not overwrite the SQL document; republish from SQL restores both routes.
    assertTrue(brandImport.importMissing().isEmpty());
    BrandDocument stored = documents.findBySlug("cafe").orElseThrow();
    assertEquals("3,40 €", firstEspressoPrice(stored.documentJson()));

    String restored =
        publisher.publishDocument(stored.slug(), stored.documentJson(), "could not restore");
    assertTrue(restored.isBlank(), restored);
    documents.markLive(stored.slug(), stored.revision());
    assertLiveContains("3,40 €");
    assertEnglishLiveContains("3,40 €");
  }

  private void assertLiveContains(String price) throws Exception {
    Path de = publisher.livePlacesRoot().resolve("cafe").resolve("index.html");
    assertTrue(Files.isRegularFile(de), "missing DE place page");
    String html = Files.readString(de, StandardCharsets.UTF_8);
    assertTrue(html.contains(price), "DE page missing price " + price);
  }

  private void assertEnglishLiveContains(String price) throws Exception {
    Path en = publisher.livePlacesRoot().resolve("cafe").resolve("en").resolve("index.html");
    assertTrue(Files.isRegularFile(en), "missing EN place page");
    String html = Files.readString(en, StandardCharsets.UTF_8);
    assertTrue(html.contains(price), "EN page missing price " + price);
  }

  private static BrandProfile withEspressoPrice(BrandProfile profile, String price) {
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
                                    "Espresso".equals(item.name())
                                        ? new BrandProfile.Dish(item.id(), item.name(), item.detail(), price)
                                        : item)
                            .toList()))
            .toList();
    // Linden seed omits addressLocality; brand-edit requires a city on apply.
    String city =
        profile.city() == null || profile.city().isBlank()
            ? (profile.place() == null || profile.place().isBlank() ? "Siegen" : profile.place())
            : profile.city();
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

  private static String firstEspressoPrice(String documentJson) throws Exception {
    JsonNode groups = JSON.readTree(documentJson).path("menuGroups");
    for (JsonNode group : groups) {
      for (JsonNode item : group.path("items")) {
        if ("Espresso".equals(item.path("name").asString())) {
          return item.path("price").asString();
        }
      }
    }
    return "";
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

  private static void deleteTree(Path root) throws Exception {
    if (!Files.exists(root)) return;
    try (Stream<Path> walk = Files.walk(root)) {
      walk.sorted(Comparator.reverseOrder()).forEach(path -> {
        try {
          Files.deleteIfExists(path);
        } catch (Exception ignored) {
          // best-effort
        }
      });
    }
  }
}
