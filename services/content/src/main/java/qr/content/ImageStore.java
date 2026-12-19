package qr.content;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Accepts a tenant photo only after the real bytes are a JPEG or PNG within the size limit. */
@Component
public class ImageStore {
  public static final int MAX_BYTES = 2_000_000;
  private static final SecureRandom RANDOM = new SecureRandom();
  private final Path root;

  public ImageStore(@Value("${publish.dir}") String publishDir) {
    this.root = Path.of(publishDir).resolve("images");
  }

  public Stored save(String slug, String filename, String declaredType, String alt, byte[] bytes) throws IOException {
    if (!slug.matches("[a-z0-9-]{1,64}")) {
      throw new IllegalArgumentException("Unknown business.");
    }
    String cleanAlt = alt == null ? "" : alt.trim();
    if (cleanAlt.isEmpty() || cleanAlt.length() > 160) {
      throw new IllegalArgumentException("Add alternative text.");
    }
    if (bytes == null || bytes.length == 0) {
      throw new IllegalArgumentException("Choose a photo.");
    }
    if (bytes.length > MAX_BYTES) {
      throw new IllegalArgumentException("That photo is too large.");
    }
    String actual = sniff(bytes);
    if (actual == null) {
      throw new IllegalArgumentException("That file is not a photo.");
    }
    if (!matchesDeclared(actual, declaredType) || !matchesName(actual, filename)) {
      throw new IllegalArgumentException("That file is not the type it claims.");
    }
    BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
    if (image == null || image.getWidth() < 1 || image.getHeight() < 1 || image.getWidth() > 4000 || image.getHeight() > 4000) {
      throw new IllegalArgumentException("That file is not a photo.");
    }
    String id = newId();
    Path dir = root.resolve(slug);
    Files.createDirectories(dir);
    Path photo = dir.resolve(id + ".jpg");
    BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
    rgb.getGraphics().drawImage(image, 0, 0, null);
    if (!ImageIO.write(rgb, "jpg", photo.toFile())) {
      throw new IOException("Could not store the photo.");
    }
    Files.writeString(dir.resolve(id + ".json"), "{\"slug\":\"" + slug + "\",\"alt\":\"" + escape(cleanAlt) + "\"}\n", StandardCharsets.UTF_8);
    return new Stored(id, slug, cleanAlt, "/media/" + slug + "/" + id);
  }

  public Stored find(String slug, String id) throws IOException {
    if (!slug.matches("[a-z0-9-]{1,64}") || !id.matches("[a-f0-9]{16}")) {
      return null;
    }
    Path meta = root.resolve(slug).resolve(id + ".json");
    Path photo = root.resolve(slug).resolve(id + ".jpg");
    if (!Files.isRegularFile(meta) || !Files.isRegularFile(photo)) {
      return null;
    }
    String json = Files.readString(meta, StandardCharsets.UTF_8);
    String owner = field(json, "slug");
    if (!slug.equals(owner)) {
      return null;
    }
    return new Stored(id, slug, field(json, "alt"), "/media/" + slug + "/" + id);
  }

  public byte[] bytes(String slug, String id) throws IOException {
    Stored stored = find(slug, id);
    if (stored == null) {
      return null;
    }
    return Files.readAllBytes(root.resolve(slug).resolve(id + ".jpg"));
  }

  private static String sniff(byte[] bytes) {
    if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
      return "image/jpeg";
    }
    if (bytes.length >= 8
        && (bytes[0] & 0xFF) == 0x89
        && bytes[1] == 0x50
        && bytes[2] == 0x4E
        && bytes[3] == 0x47
        && bytes[4] == 0x0D
        && bytes[5] == 0x0A
        && bytes[6] == 0x1A
        && bytes[7] == 0x0A) {
      return "image/png";
    }
    return null;
  }

  private static boolean matchesDeclared(String actual, String declared) {
    if (declared == null || declared.isBlank()) {
      return true;
    }
    String type = declared.toLowerCase(Locale.ROOT).split(";", 2)[0].trim();
    if ("image/jpg".equals(type)) {
      type = "image/jpeg";
    }
    return actual.equals(type);
  }

  private static boolean matchesName(String actual, String filename) {
    if (filename == null || filename.isBlank() || !filename.contains(".")) {
      return true;
    }
    String ext = filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    if ("image/jpeg".equals(actual)) {
      return ext.equals("jpg") || ext.equals("jpeg");
    }
    return ext.equals("png");
  }

  private static String newId() {
    byte[] raw = new byte[8];
    RANDOM.nextBytes(raw);
    return HexFormat.of().formatHex(raw);
  }

  private static String escape(String value) {
    return value.replace("\\", "\\\\").replace("\"", "\\\"");
  }

  private static String field(String json, String key) {
    String needle = "\"" + key + "\":\"";
    int start = json.indexOf(needle);
    if (start < 0) {
      return "";
    }
    int from = start + needle.length();
    int end = json.indexOf('"', from);
    return end < 0 ? "" : json.substring(from, end);
  }

  public record Stored(String id, String slug, String alt, String path) {}
}
