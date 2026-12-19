package qr.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** QR-29: a new café publishes from the desk store; Linden files stay unchanged. */
class AssistedFirstPublishTest {
  @TempDir Path temp;
  private Path pageDir;
  private Path publishDir;
  private BusinessService businesses;
  private ProfileStore profiles;
  private BrandPublisher publisher;

  @BeforeEach
  void setUp() throws Exception {
    pageDir = resolvePageDir();
    publishDir = temp.resolve("publish");
    Files.createDirectories(publishDir);
    DriverManagerDataSource ds =
        new DriverManagerDataSource(
            "jdbc:h2:mem:assisted-publish-" + System.nanoTime() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
            "sa",
            "");
    JdbcTemplate jdbc = new JdbcTemplate(ds);
    new SchemaMigrator(jdbc).upgradeSchema();
    CompanyRepository companies = new CompanyRepository(jdbc);
    BrandDocumentRepository documents = new BrandDocumentRepository(jdbc);
    BrandRevisionRepository revisions = new BrandRevisionRepository(jdbc);
    publisher = new BrandPublisher(pageDir.toString(), publishDir.toString());
    businesses = new BusinessService(companies, publisher, documents);
    profiles =
        new ProfileStore(publisher, companies, documents, revisions, new BrandDraftRepository(jdbc));
    companies.upsertSeed("cafe", "Linden Café", "cafe", "Europe/Berlin", "de");
    assertTrue(new BrandImport(companies, documents, publisher).importMissing().contains("cafe"));
    new MenuLedgerBootstrap(companies, documents, revisions, publisher).backfill();
  }

  @Test
  void newCafePublishesWithoutChangingLindenFiles() throws Exception {
    String cafeBrand = digest(pageDir.resolve("brands").resolve("cafe.js"));
    String cafePage = digest(pageDir.resolve("places").resolve("cafe").resolve("index.html"));

    BusinessService.Created created =
        businesses.create(
            new BusinessService.Draft(
                "Hafen Cafe",
                "cafe",
                "Gori",
                "Chavchavadze 4",
                "+995 555 111 222",
                "A small cafe for guests who want coffee and a short lunch."));
    assertTrue(created.warning() == null || created.warning().isBlank(), created.warning());
    Path live = publisher.livePlacesRoot().resolve(created.slug()).resolve("index.html");
    assertTrue(Files.isRegularFile(live), "new cafe public page missing");
    String first = Files.readString(live, StandardCharsets.UTF_8);
    assertTrue(first.contains("Hafen Cafe"), first);

    BrandProfile start = profiles.load(created.slug());
    BrandProfile ready = withMenu(start, "https://example.test/hafen");
    String published = profiles.save(created.slug(), ready, "operator@localhost");
    assertTrue(published == null || published.isBlank(), published);
    String html = Files.readString(live, StandardCharsets.UTF_8);
    assertTrue(html.contains("Espresso"), html);
    assertTrue(html.contains("2,60 €"), html);
    Path guestBrand = publisher.liveBrandsRoot().resolve(created.slug() + ".js");
    assertTrue(Files.isRegularFile(guestBrand), "guest brand file missing");
    String brandJs = Files.readString(guestBrand, StandardCharsets.UTF_8);
    assertTrue(brandJs.contains("Espresso"), brandJs);
    assertTrue(brandJs.contains("\"layout\":\"dining\""), brandJs);

    BrandProfile bad = withMenu(profiles.load(created.slug()), "http://example.test/hafen");
    BusinessService.ManageException error =
        assertThrows(
            BusinessService.ManageException.class,
            () -> profiles.save(created.slug(), bad, "operator@localhost"));
    assertTrue(error.getMessage().contains("could not be saved") || error.getMessage().contains("https"));

    assertEquals(cafeBrand, digest(pageDir.resolve("brands").resolve("cafe.js")));
    assertEquals(cafePage, digest(pageDir.resolve("places").resolve("cafe").resolve("index.html")));
  }

  private static BrandProfile withMenu(BrandProfile profile, String href) {
    return new BrandProfile(
        profile.name(),
        profile.description(),
        profile.about(),
        profile.street(),
        profile.postalCode(),
        profile.city(),
        profile.place(),
        profile.phone(),
        List.of(new BrandProfile.Hour("Mo–Fr", List.of(1, 2, 3, 4, 5), "08:00", "18:00")),
        List.of(),
        List.of(
            new BrandProfile.MenuGroup(
                "bar",
                "Bar",
                "",
                List.of(new BrandProfile.Dish("espresso", "Espresso", "", "2,60 €")))),
        List.of(),
        List.of(new BrandProfile.Link("Website", href)),
        profile.revision());
  }

  private static String digest(Path file) throws Exception {
    byte[] hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
    return HexFormat.of().formatHex(hash);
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
