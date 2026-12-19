package qr.content;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DishPassportPublishTest {
  @TempDir Path temp;

  @Test
  void unapprovedTranslationStaysPrivateAndUnknownAllergenIsNotSafe() throws Exception {
    Path pageDir = resolvePageDir();
    Path publishDir = temp.resolve("publish");
    Files.createDirectories(publishDir);
    BrandPublisher publisher = new BrandPublisher(pageDir.toString(), publishDir.toString());
    String json =
        """
        {"id":"passport-menu","name":"Passport Menu","ui":{"lang":"de"},
         "profile":{"index":false,"schemaType":"CafeOrCoffeeShop"},
         "menuGroups":[{"id":"kueche","title":"Küche","items":[{"id":"suppe","name":"Tagessuppe","price":"7,50 €",
           "passport":{"translations":{"en":{"name":"Hidden soup","approved":false}},
           "allergens":{"gluten":"unknown","milk":"absent","nuts":"contains"}}}]}],
         "locales":{"en":{"name":"Passport Menu"}}}
        """;
    String warning = publisher.publishDocument("passport-menu", json, "publish failed");
    assertTrue(warning == null || warning.isBlank(), warning);
    String brand = Files.readString(publishDir.resolve("live/brands/passport-menu.js"), StandardCharsets.UTF_8);
    String german = Files.readString(publishDir.resolve("live/places/passport-menu/index.html"), StandardCharsets.UTF_8);
    String english =
        Files.readString(publishDir.resolve("live/places/passport-menu/en/index.html"), StandardCharsets.UTF_8);
    assertFalse(brand.contains("Hidden soup"), brand);
    assertFalse(english.contains("Hidden soup"), english);
    assertTrue(german.contains("Gluten: nicht bestätigt"), german);
    assertTrue(german.contains("Milch: bestätigt nicht enthalten"), german);
    assertTrue(german.contains("Enthält Nüsse"), german);
    assertFalse(german.toLowerCase().contains("safe"));
    assertFalse(german.contains("sicher"));
    assertTrue(english.contains("Gluten: not confirmed"), english);
    assertTrue(english.contains("Tagessuppe"), english);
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
