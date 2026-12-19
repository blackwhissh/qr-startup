package qr.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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

/** QR-27: rename/reorder keep IDs, revert writes a new revision, both public surfaces share the price. */
class MenuLedgerTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @TempDir Path temp;
  private Path pageDir;
  private Path publishDir;
  private JdbcTemplate jdbc;
  private BrandDocumentRepository documents;
  private BrandRevisionRepository revisions;
  private BrandPublisher publisher;
  private ProfileStore profiles;
  private BrandImport brandImport;
  private MenuLedgerBootstrap bootstrap;

  @BeforeEach
  void setUp() throws Exception {
    pageDir = resolvePageDir();
    publishDir = temp.resolve("publish");
    Files.createDirectories(publishDir);

    DriverManagerDataSource ds =
        new DriverManagerDataSource(
            "jdbc:h2:mem:menu-ledger-" + System.nanoTime() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
            "sa",
            "");
    jdbc = new JdbcTemplate(ds);
    new SchemaMigrator(jdbc).upgradeSchema();
    CompanyRepository companies = new CompanyRepository(jdbc);
    documents = new BrandDocumentRepository(jdbc);
    revisions = new BrandRevisionRepository(jdbc);
    publisher = new BrandPublisher(pageDir.toString(), publishDir.toString());
    profiles = new ProfileStore(publisher, companies, documents, revisions, new BrandDraftRepository(jdbc));
    brandImport = new BrandImport(companies, documents, publisher);
    bootstrap = new MenuLedgerBootstrap(companies, documents, revisions, publisher);

    companies.upsertSeed("cafe", "Linden Café", "cafe", "Europe/Berlin", "de");
    assertTrue(brandImport.importMissing().contains("cafe"));
    bootstrap.backfill();
  }

  @AfterEach
  void tearDown() throws Exception {
    if (Files.exists(publishDir)) {
      try (Stream<Path> walk = Files.walk(publishDir)) {
        walk.sorted(Comparator.reverseOrder())
            .forEach(
                path -> {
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
  void renameAndReorderPreserveIds() throws Exception {
    BrandProfile profile = profiles.load("cafe");
    String espressoId = itemId(profile, "Espresso");
    String barId = groupId(profile, "Bar");
    assertFalse(espressoId.isBlank());
    assertFalse(barId.isBlank());

    List<BrandProfile.MenuGroup> groups = new ArrayList<>(profile.groups());
    BrandProfile.MenuGroup bar = groups.remove(groupIndex(groups, barId));
    List<BrandProfile.Dish> items = new ArrayList<>(bar.items());
    int espresso = itemIndex(items, espressoId);
    BrandProfile.Dish dish = items.remove(espresso);
    items.add(0, new BrandProfile.Dish(dish.id(), "Espresso doppio", dish.detail(), dish.price()));
    groups.add(0, new BrandProfile.MenuGroup(bar.id(), "Kaffee und Wein", bar.note(), items));

    String warning = profiles.save("cafe", withGroups(profile, groups), "owner@example.test");
    assertTrue(warning == null || warning.isBlank(), warning);

    BrandProfile saved = profiles.load("cafe");
    assertEquals(barId, saved.groups().get(0).id());
    assertEquals("Kaffee und Wein", saved.groups().get(0).title());
    assertEquals(espressoId, saved.groups().get(0).items().get(0).id());
    assertEquals("Espresso doppio", saved.groups().get(0).items().get(0).name());
    assertEquals(profile.revision() + 1, saved.revision());

    JsonNode stored = JSON.readTree(documents.findBySlug("cafe").orElseThrow().documentJson());
    assertEquals(barId, stored.path("menuGroups").get(0).path("id").asString());
    assertEquals(espressoId, stored.path("menuGroups").get(0).path("items").get(0).path("id").asString());
    assertEquals(
        espressoId, stored.path("locales").path("en").path("menuGroups").get(0).path("items").get(0).path("id").asString());
  }

  @Test
  void revertCreatesNewRevisionAndBothSurfacesSharePrice() throws Exception {
    BrandProfile start = profiles.load("cafe");
    long first = start.revision();
    String original = itemPrice(start, "espresso");
    assertFalse(original.isBlank());

    String warning = profiles.save("cafe", withEspressoPrice(start, "3,80 €"), "owner@example.test");
    assertTrue(warning == null || warning.isBlank(), warning);
    BrandProfile changed = profiles.load("cafe");
    assertEquals("3,80 €", itemPrice(changed, "espresso"));
    assertLiveContains("3,80 €");
    assertEnglishLiveContains("3,80 €");
    assertEquals(
        "3,80 €",
        revisions.pricesAt("cafe", changed.revision()).stream()
            .filter(row -> "espresso".equals(row.itemId()))
            .findFirst()
            .orElseThrow()
            .price());

    String reverted = profiles.revert("cafe", first, changed.revision(), "owner@example.test");
    assertTrue(reverted == null || reverted.isBlank(), reverted);
    BrandProfile restored = profiles.load("cafe");
    assertEquals(changed.revision() + 1, restored.revision());
    assertEquals(original, itemPrice(restored, "espresso"));
    assertEquals("espresso", itemId(restored, itemName(restored, "espresso")));
    assertLiveContains(original);
    assertEnglishLiveContains(original);
    assertTrue(revisions.document("cafe", restored.revision()).isPresent());
    assertEquals(
        original,
        revisions.pricesAt("cafe", restored.revision()).stream()
            .filter(row -> "espresso".equals(row.itemId()))
            .findFirst()
            .orElseThrow()
            .price());
    assertTrue(
        revisions.list("cafe").stream().anyMatch(row -> "owner@example.test".equals(row.editor())));
  }

  private void assertLiveContains(String price) throws Exception {
    Path de = publisher.livePlacesRoot().resolve("cafe").resolve("index.html");
    String html = Files.readString(de, StandardCharsets.UTF_8);
    assertTrue(html.contains(price), "DE page missing price " + price);
    assertTrue(html.contains("data-item-id=\"espresso\""), "DE page missing espresso id");
  }

  private void assertEnglishLiveContains(String price) throws Exception {
    Path en = publisher.livePlacesRoot().resolve("cafe").resolve("en").resolve("index.html");
    String html = Files.readString(en, StandardCharsets.UTF_8);
    assertTrue(html.contains(price), "EN page missing price " + price);
    assertTrue(html.contains("data-item-id=\"espresso\""), "EN page missing espresso id");
  }

  private static BrandProfile withGroups(BrandProfile profile, List<BrandProfile.MenuGroup> groups) {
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
                                    "espresso".equals(item.id())
                                        ? new BrandProfile.Dish(item.id(), item.name(), item.detail(), price)
                                        : item)
                            .toList()))
            .toList();
    return withGroups(profile, groups);
  }

  private static String groupId(BrandProfile profile, String title) {
    return profile.groups().stream()
        .filter(group -> title.equals(group.title()))
        .map(BrandProfile.MenuGroup::id)
        .findFirst()
        .orElse("");
  }

  private static int groupIndex(List<BrandProfile.MenuGroup> groups, String id) {
    for (int i = 0; i < groups.size(); i++) {
      if (id.equals(groups.get(i).id())) return i;
    }
    throw new AssertionError("missing group " + id);
  }

  private static String itemId(BrandProfile profile, String name) {
    for (BrandProfile.MenuGroup group : profile.groups()) {
      for (BrandProfile.Dish item : group.items()) {
        if (name.equals(item.name())) return item.id() == null ? "" : item.id();
      }
    }
    return "";
  }

  private static int itemIndex(List<BrandProfile.Dish> items, String id) {
    for (int i = 0; i < items.size(); i++) {
      if (id.equals(items.get(i).id())) return i;
    }
    throw new AssertionError("missing item " + id);
  }

  private static String itemPrice(BrandProfile profile, String id) {
    for (BrandProfile.MenuGroup group : profile.groups()) {
      for (BrandProfile.Dish item : group.items()) {
        if (id.equals(item.id())) return item.price() == null ? "" : item.price();
      }
    }
    return "";
  }

  private static String itemName(BrandProfile profile, String id) {
    for (BrandProfile.MenuGroup group : profile.groups()) {
      for (BrandProfile.Dish item : group.items()) {
        if (id.equals(item.id())) return item.name();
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
}
