package qr.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** QR-39: sold out publishes immediately, leaves a draft private, and does not change another location. */
class SoldOutPublishTest {
  @TempDir Path temp;
  private Path publishDir;
  private BrandDocumentRepository documents;
  private BrandPublisher publisher;
  private ProfileStore profiles;
  private CompanyRepository companies;

  @BeforeEach
  void setUp() throws Exception {
    Path pageDir = resolvePageDir();
    publishDir = temp.resolve("publish");
    Files.createDirectories(publishDir);
    DriverManagerDataSource ds =
        new DriverManagerDataSource(
            "jdbc:h2:mem:sold-out-" + System.nanoTime() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
    JdbcTemplate jdbc = new JdbcTemplate(ds);
    new SchemaMigrator(jdbc).upgradeSchema();
    companies = new CompanyRepository(jdbc);
    documents = new BrandDocumentRepository(jdbc);
    BrandRevisionRepository revisions = new BrandRevisionRepository(jdbc);
    publisher = new BrandPublisher(pageDir.toString(), publishDir.toString());
    profiles = new ProfileStore(publisher, companies, documents, revisions, new BrandDraftRepository(jdbc));
    companies.upsertSeed("cafe", "Linden Café", "cafe", "Europe/Berlin", "de");
    BrandImport brandImport = new BrandImport(companies, documents, publisher);
    assertTrue(brandImport.importMissing().contains("cafe"));
    new MenuLedgerBootstrap(companies, documents, revisions, publisher).backfill();
    publisher.publishDocument("cafe", documents.findBySlug("cafe").orElseThrow().documentJson(), "no");
  }

  @Test
  void soldOutPublishesBothPagesAndKeepsDraftAndOtherLocation() throws Exception {
    BrandProfile start = profiles.load("cafe");
    profiles.saveDraft("cafe", start, "owner@example.test");
    String otherJson = documents.findBySlug("cafe").orElseThrow().documentJson();
    long otherCompany = companies.insert("other-cafe", "Other Cafe", "cafe", "Europe/Berlin", "de");
    documents.insert(otherCompany, "other-cafe", otherJson, 1, 1);

    String warning = profiles.setAvailability("cafe", "granola-joghurt", false, "staff@example.test");
    assertTrue(warning == null || warning.isBlank(), warning);
    assertTrue(profiles.hasDraft("cafe"));
    assertEquals(start.revision(), documents.findBySlug("cafe").orElseThrow().revision() - 1);

    String live = liveHtml("cafe");
    assertTrue(live.contains("Ausverkauft"), live);
    assertTrue(live.contains("data-item-id=\"granola-joghurt\""));
    String brand = Files.readString(publishDir.resolve("live/brands/cafe.js"), StandardCharsets.UTF_8);
    assertTrue(brand.contains("\"available\":false") || brand.contains("\"available\": false"), brand);

    assertEquals(otherJson, documents.findBySlug("other-cafe").orElseThrow().documentJson());
    assertEquals(1, documents.findBySlug("other-cafe").orElseThrow().revision());

    BrandProfile draft = profiles.load("cafe");
    String published = profiles.save("cafe", draft, "owner@example.test");
    assertTrue(published == null || published.isBlank(), published);
    assertTrue(liveHtml("cafe").contains("Ausverkauft"));
  }

  private String liveHtml(String slug) throws Exception {
    return Files.readString(publisher.livePlacesRoot().resolve(slug).resolve("index.html"), StandardCharsets.UTF_8);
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
