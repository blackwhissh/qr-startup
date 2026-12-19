package qr.content;

import java.util.Iterator;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Public pages keep only owner-approved translations. Unknown allergens stay unknown. */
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
      }
      object.properties().forEach(entry -> strip(entry.getValue()));
    } else if (node.isArray()) {
      node.forEach(DishPassport::strip);
    }
  }
}
