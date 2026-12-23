package qr.content;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DishProvenancePublishTest {
  @TempDir Path temp;

  @Test
  void hidesUnverifiedAndExpiredOriginAndKeepsAllergenWarnings() throws Exception {
    Path pageDir = resolvePageDir();
    Path publishDir = temp.resolve("publish");
    Files.createDirectories(publishDir);
    BrandPublisher publisher = new BrandPublisher(pageDir.toString(), publishDir.toString());
    String tomorrow = LocalDate.now(ZoneOffset.UTC).plusDays(1).toString();
    String yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(1).toString();
    String json =
        """
        {"id":"passport-menu","name":"Passport Menu","ui":{"lang":"de"},
         "profile":{"index":false,"schemaType":"CafeOrCoffeeShop"},
         "menuGroups":[{"id":"kueche","title":"Küche","items":[
           {"id":"suppe","name":"Tagessuppe","price":"7,50 €",
            "passport":{"allergens":{"nuts":"contains"},
              "origin":{"supplier":"Hof Nord","place":"Gori","approved":true,"expires":"%s"}}},
           {"id":"brot","name":"Brot","price":"3,00 €",
            "passport":{"allergens":{"gluten":"contains"},
              "origin":{"supplier":"Hidden Mill","place":"Secret","approved":false,"expires":"%s"}}},
           {"id":"kuchen","name":"Kuchen","price":"4,00 €",
            "passport":{"allergens":{"milk":"unknown"},
              "origin":{"supplier":"Old Farm","place":"Past","approved":true,"expires":"%s"}}}
         ]}],
         "locales":{"en":{"name":"Passport Menu"}}}
        """
            .formatted(tomorrow, tomorrow, yesterday);
    String warning = publisher.publishDocument("passport-menu", json, "publish failed");
    assertTrue(warning == null || warning.isBlank(), warning);
    String german = Files.readString(publishDir.resolve("live/places/passport-menu/index.html"), StandardCharsets.UTF_8);
    assertTrue(german.contains("Hof Nord"), german);
    assertTrue(german.contains("Gori"), german);
    assertFalse(german.contains("Hidden Mill"), german);
    assertFalse(german.contains("Old Farm"), german);
    assertTrue(german.contains("Enthält Nüsse"), german);
    assertTrue(german.contains("Enthält Gluten"), german);
    assertTrue(german.contains("Milch: nicht bestätigt"), german);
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
