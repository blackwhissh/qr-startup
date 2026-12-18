package qr.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** QR-18: content create with a stable request key is idempotent across retries. */
class CompanyCreateIdempotencyTest {
  private static final String REQUEST_KEY = "qr18contentkey0001bbbbbbbbbbbbbb";

  @TempDir Path temp;
  private Path pageDir;
  private Path publishDir;
  private JdbcTemplate jdbc;
  private BusinessService businesses;

  @BeforeEach
  void setUp() throws Exception {
    pageDir = resolvePageDir();
    assertTrue(Files.isDirectory(pageDir.resolve("brands")), "missing page/brands at " + pageDir);
    publishDir = temp.resolve("publish");
    Files.createDirectories(publishDir);

    DriverManagerDataSource ds =
        new DriverManagerDataSource(
            "jdbc:h2:mem:content-create-idemp-" + System.nanoTime() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
            "sa",
            "");
    jdbc = new JdbcTemplate(ds);
    new SchemaMigrator(jdbc).upgradeSchema();
    CompanyRepository companies = new CompanyRepository(jdbc);
    BrandDocumentRepository documents = new BrandDocumentRepository(jdbc);
    BrandPublisher publisher = new BrandPublisher(pageDir.toString(), publishDir.toString());
    businesses = new BusinessService(companies, publisher, documents);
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
                    // temp cleanup is best-effort
                  }
                });
      }
    }
  }

  @Test
  void retryWithSameRequestKeyReturnsOneCompany() {
    BusinessService.Draft draft =
        new BusinessService.Draft(
            "Idempotent Grill",
            "restaurant",
            "Gori",
            "Rustaveli 2",
            "+995 555 222 333",
            "Grilled dishes for evening guests near the square.",
            REQUEST_KEY);

    BusinessService.Created first = businesses.create(draft);
    BusinessService.Created second = businesses.create(draft);

    assertEquals(first.slug(), second.slug());
    assertEquals(1, jdbc.queryForObject("select count(*) from companies", Integer.class));
    assertEquals(
        1,
        jdbc.queryForObject(
            "select count(*) from companies where request_key = ?", Integer.class, REQUEST_KEY));
    assertEquals(1, jdbc.queryForObject("select count(*) from brand_documents", Integer.class));
  }

  private static Path resolvePageDir() {
    Path cwd = Path.of("").toAbsolutePath();
    Path[] candidates = {
      cwd.resolve("page"),
      cwd.resolve("../page").normalize(),
      cwd.resolve("../../page").normalize(),
      cwd.getParent() != null ? cwd.getParent().resolve("page") : null
    };
    for (Path candidate : candidates) {
      if (candidate != null && Files.isDirectory(candidate.resolve("brands"))) return candidate;
    }
    return cwd.resolve("page");
  }
}
