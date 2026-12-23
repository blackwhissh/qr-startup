package qr.content;

import java.util.Iterator;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Public pages keep only owner-approved translations and current origin claims. Unknown allergens stay unknown. */
public final class DishPassport {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private DishPassport() {}

  public static String publicDocument(String documentJson) {
    try {
      JsonNode root = JSON.readTree(documentJson);
      strip(root);
      return JSON.writeValueAsString(root);
    } catch (RuntimeException error) {
      return documentJson;
    }
  }

  static boolean originVisible(JsonNode origin) {
    if (origin == null || !origin.path("approved").asBoolean(false)) return false;
    String expires = origin.path("expires").asText("");
    if (!expires.matches("\\d{4}-\\d{2}-\\d{2}")) return false;
    return expires.compareTo(java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString()) >= 0;
  }

  private static void strip(JsonNode node) {
    if (node == null) {
      return;
    }
    if (node.isObject()) {
      ObjectNode object = (ObjectNode) node;
      JsonNode passport = object.get("passport");
      if (passport instanceof ObjectNode passportObject) {
        JsonNode translations = passportObject.get("translations");
        if (translations instanceof ObjectNode translationObject) {
          Iterator<Map.Entry<String, JsonNode>> fields = translationObject.properties().iterator();
          java.util.List<String> drop = new java.util.ArrayList<>();
          while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if (!field.getValue().path("approved").asBoolean(false)) {
              drop.add(field.getKey());
            }
          }
          drop.forEach(translationObject::remove);
        }
        JsonNode origin = passportObject.get("origin");
        if (origin != null && !originVisible(origin)) {
          passportObject.remove("origin");
        }
      }
      object.properties().forEach(entry -> strip(entry.getValue()));
    } else if (node.isArray()) {
      node.forEach(DishPassport::strip);
    }
  }
}
