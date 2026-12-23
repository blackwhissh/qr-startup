package qr.desk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** QR-60: German, English, and Georgian catalogs share the same keys. */
class LocaleCatalogTest {
  @Test
  void catalogsShareKeysAndLeaveOwnerMenuTextAlone() throws Exception {
    Path page = Path.of("page/i18n/messages.json");
    if (!Files.exists(page)) page = Path.of("../../page/i18n/messages.json");
    Path desk = Path.of("src/main/resources/i18n/messages.json");
    if (!Files.exists(desk)) desk = Path.of("services/desk/src/main/resources/i18n/messages.json");
    assertEquals(Files.readString(page).trim(), Files.readString(desk).trim());

    JsonNode root = JsonMapper.builder().build().readTree(page.toFile());
    assertFalse(root.isEmpty());
    root.properties()
        .forEach(
            entry -> {
              Set<String> langs = Set.of("de", "en", "ka");
              langs.forEach(
                  lang -> {
                    assertTrue(entry.getValue().path(lang).isTextual(), entry.getKey() + " " + lang);
                    assertFalse(entry.getValue().path(lang).asString().isBlank(), entry.getKey() + " " + lang);
                  });
              assertEquals(3, entry.getValue().size(), entry.getKey());
            });
    assertEquals(UiCatalog.messages().keySet(), fieldNames(root));
    assertEquals("19,00 €", UiCatalog.money("de", 1900, "EUR"));
    assertEquals("€19.00", UiCatalog.money("en", 1900, "EUR"));
    assertEquals("19,00 ₾", UiCatalog.money("ka", 1900, "GEL"));
    assertEquals("Speisekarte", UiCatalog.text("de", "guest.menu"));
    assertEquals("მენიუ", UiCatalog.text("ka", "guest.menu"));
  }

  private static Set<String> fieldNames(JsonNode root) {
    java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
    root.properties().forEach(entry -> names.add(entry.getKey()));
    return names;
  }
}
