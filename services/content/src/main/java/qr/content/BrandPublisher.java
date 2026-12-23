package qr.content;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Stages brand JS and generated place HTML outside the release tree, then switches a slug's
 * language routes together. SQL remains the system of record; this class only derives files.
 */
@Component
public class BrandPublisher {
  private static final Logger log = LoggerFactory.getLogger(BrandPublisher.class);
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final Path pageDir;
  private final Path publishDir;

  public BrandPublisher(
      @Value("${analytics.page-dir}") String pageDir,
      @Value("${analytics.publish-dir}") String publishDir) {
    this.pageDir = Path.of(pageDir).toAbsolutePath().normalize();
    this.publishDir = Path.of(publishDir).toAbsolutePath().normalize();
  }

  public Path pageDir() {
    return pageDir;
  }

  public Path livePlacesRoot() {
    return publishDir.resolve("live").resolve("places");
  }

  public Path liveBrandsRoot() {
    return publishDir.resolve("live").resolve("brands");
  }

  public Path seedBrandFile(String slug) {
    return pageDir.resolve("brands").resolve(slug + ".js");
  }

  public boolean seedExists(String slug) {
    return Files.exists(seedBrandFile(slug));
  }

  /** True when a seed brand file or a live published place exists. */
  public boolean exists(String slug) {
    return seedExists(slug) || Files.exists(livePlacesRoot().resolve(slug).resolve("index.html"));
  }

  public String readSeedBrandJson(String slug) throws IOException {
    if (!safeSlug(slug)) throw new IOException("Unknown business");
    Path file = seedBrandFile(slug);
    if (!Files.exists(file)) throw new IOException("Missing brand seed");
    return runNode(List.of("node", "brand-edit.mjs", "read-document", slug), null, pageDir, pageDir).trim();
  }

  public String applyProfileToDocument(String documentJson, String slug, String profileJson) throws IOException {
    if (!safeSlug(slug)) throw new IOException("Unknown business");
    Path stage = Files.createTempDirectory(ensureTmp(), "edit-" + slug + "-");
    try {
      Path brands = stage.resolve("brands");
      Files.createDirectories(brands);
      Path file = brands.resolve(slug + ".js");
      Files.writeString(file, brandSource(documentJson), StandardCharsets.UTF_8);
      runNode(
          List.of("node", pageDir.resolve("brand-edit.mjs").toString(), "apply", slug),
          profileJson,
          stage,
          stage);
      return runNode(
              List.of("node", pageDir.resolve("brand-edit.mjs").toString(), "read-document", slug),
              null,
              stage,
              stage)
          .trim();
    } finally {
      deleteTree(stage);
    }
  }

  public String editableProfileJson(String documentJson, String slug) throws IOException {
    if (!safeSlug(slug)) throw new IOException("Unknown business");
    Path stage = Files.createTempDirectory(ensureTmp(), "view-" + slug + "-");
    try {
      Path brands = stage.resolve("brands");
      Files.createDirectories(brands);
      Files.writeString(brands.resolve(slug + ".js"), brandSource(documentJson), StandardCharsets.UTF_8);
      return runNode(
              List.of("node", pageDir.resolve("brand-edit.mjs").toString(), "read", slug), null, stage, stage)
          .trim();
    } finally {
      deleteTree(stage);
    }
  }

  public Path writeSeed(String slug, BusinessService.Draft draft) throws IOException {
    Path brands = pageDir.resolve("brands").normalize();
    Path file = brands.resolve(slug + ".js").normalize();
    if (!file.startsWith(brands)) throw new IOException("Brand path is outside the page folder");
    Files.createDirectories(brands);
    Files.writeString(file, source(slug, draft), StandardCharsets.UTF_8);
    return file;
  }

  public String documentJsonFromDraft(String slug, BusinessService.Draft draft) throws IOException {
    Path stage = Files.createTempDirectory(ensureTmp(), "draft-" + slug + "-");
    try {
      Path brands = stage.resolve("brands");
      Files.createDirectories(brands);
      Files.writeString(brands.resolve(slug + ".js"), source(slug, draft), StandardCharsets.UTF_8);
      return runNode(
              List.of("node", pageDir.resolve("brand-edit.mjs").toString(), "read-document", slug),
              null,
              stage,
              stage)
          .trim();
    } finally {
      deleteTree(stage);
    }
  }

  public void remove(String slug) {
    delete(seedBrandFile(slug));
    removeLive(slug);
  }

  public void removeLive(String slug) {
    Path place = livePlacesRoot().resolve(slug).normalize();
    if (place.startsWith(livePlacesRoot())) deleteTree(place);
    Path brand = liveBrandsRoot().resolve(slug + ".js").normalize();
    if (brand.startsWith(liveBrandsRoot())) delete(brand);
  }

  /** Guest card and print read brands/{slug}.js. Keep that file beside the live place HTML. */
  public void writeLiveBrand(String slug, String documentJson) throws IOException {
    documentJson = DishPassport.publicDocument(documentJson);
    if (!safeSlug(slug)) throw new IOException("Unknown business");
    Path root = liveBrandsRoot();
    Files.createDirectories(root);
    Path target = root.resolve(slug + ".js").normalize();
    if (!target.startsWith(root)) throw new IOException("Live brand path escaped publish dir");
    Path temporary = root.resolve(slug + ".js.tmp");
    Files.writeString(temporary, brandSource(documentJson), StandardCharsets.UTF_8);
    try {
      Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } catch (IOException error) {
      Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
    }
  }

  public void delete(Path file) {
    if (file == null) return;
    try {
      Files.deleteIfExists(file);
    } catch (IOException error) {
      log.warn("Could not remove {}", file.getFileName());
    }
  }

  /**
   * Writes the document into a staging tree, renders both language routes, then switches the live
   * slug directory atomically. On failure the previous live revision is left untouched.
   *
   * @return empty string on success, otherwise a warning for the caller
   */
  public String publishDocument(String slug, String documentJson, String failure) {
    if (!safeSlug(slug)) return failure;
    Path stageRoot = null;
    try {
      documentJson = DishPassport.publicDocument(documentJson);
      Files.createDirectories(ensureTmp());
      stageRoot = Files.createTempDirectory(publishDir.resolve("stage"), slug + "-");
      Path brands = stageRoot.resolve("brands");
      Path places = stageRoot.resolve("places");
      Files.createDirectories(brands);
      Files.writeString(brands.resolve(slug + ".js"), brandSource(documentJson), StandardCharsets.UTF_8);

      List<String> command = new ArrayList<>();
      command.add("node");
      command.add(pageDir.resolve("build-places.mjs").toString());
      command.add("--brands-dir");
      command.add(brands.toString());
      command.add("--places-dir");
      command.add(places.toString());
      command.add("--only");
      command.add(slug);
      command.add("--skip-site");
      command.add("--page-root");
      command.add(pageDir.toString());

      Process process =
          new ProcessBuilder(command).directory(pageDir.toFile()).redirectErrorStream(true).start();
      boolean finished = process.waitFor(45, TimeUnit.SECONDS);
      if (!finished) {
        process.destroyForcibly();
        log.warn("build-places.mjs timed out while publishing {}", slug);
        return failure;
      }
      String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      if (process.exitValue() != 0) {
        log.warn("build-places.mjs exited {} for {}: {}", process.exitValue(), slug, output.trim());
        return failure;
      }
      if (!validStagedRoutes(places, slug, documentJson)) {
        log.warn("Staged routes incomplete for {}", slug);
        return failure;
      }
      switchLive(slug, places.resolve(slug));
      writeLiveBrand(slug, documentJson);
      return "";
    } catch (InterruptedException error) {
      Thread.currentThread().interrupt();
      return failure;
    } catch (IOException error) {
      log.warn("Could not publish {}", slug, error);
      return failure;
    } finally {
      if (stageRoot != null) deleteTree(stageRoot);
    }
  }

  public String publishAllFromDocuments(Iterable<BrandDocument> documents, String failure) {
    String warning = "";
    for (BrandDocument document : documents) {
      String next = publishDocument(document.slug(), document.documentJson(), failure);
      if (!next.isBlank() && warning.isBlank()) warning = next;
    }
    return warning;
  }

  /** Full-tree rebuild used after create/delete when site files must refresh. */
  public String rebuildSiteFiles(String failure) {
    try {
      Process process =
          new ProcessBuilder("node", "build-places.mjs", "--skip-places")
              .directory(pageDir.toFile())
              .redirectErrorStream(true)
              .start();
      boolean finished = process.waitFor(30, TimeUnit.SECONDS);
      if (!finished) {
        process.destroyForcibly();
        log.warn("build-places.mjs site rebuild timed out");
        return failure;
      }
      if (process.exitValue() != 0) {
        log.warn("build-places.mjs site rebuild exited {}", process.exitValue());
        return failure;
      }
      return "";
    } catch (InterruptedException error) {
      Thread.currentThread().interrupt();
      return failure;
    } catch (IOException error) {
      log.warn("Could not rebuild site files");
      return failure;
    }
  }

  private boolean validStagedRoutes(Path places, String slug, String documentJson) {
    Path base = places.resolve(slug).resolve("index.html");
    if (!Files.isRegularFile(base)) return false;
    if (needsEnglish(documentJson)) {
      Path en = places.resolve(slug).resolve("en").resolve("index.html");
      if (!Files.isRegularFile(en)) return false;
    }
    return true;
  }

  private static boolean needsEnglish(String documentJson) {
    try {
      JsonNode locales = JSON.readTree(documentJson).path("locales");
      return locales.isObject() && locales.path("en").isObject();
    } catch (RuntimeException error) {
      return false;
    }
  }

  private void switchLive(String slug, Path stagedSlugDir) throws IOException {
    Path liveRoot = livePlacesRoot();
    Files.createDirectories(liveRoot);
    Path live = liveRoot.resolve(slug).normalize();
    if (!live.startsWith(liveRoot)) throw new IOException("Live path escaped publish dir");
    Path backup = liveRoot.resolve(slug + ".prev-" + UUID.randomUUID());
    boolean hadLive = Files.exists(live);
    if (hadLive) {
      Files.move(live, backup, StandardCopyOption.ATOMIC_MOVE);
    }
    try {
      Files.move(stagedSlugDir, live, StandardCopyOption.ATOMIC_MOVE);
    } catch (IOException error) {
      if (hadLive) {
        try {
          Files.move(backup, live, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException restoreError) {
          log.error("Failed to restore live places for {} after switch error", slug, restoreError);
        }
      }
      throw error;
    }
    if (hadLive) deleteTree(backup);
  }

  private Path ensureTmp() throws IOException {
    Path tmp = publishDir.resolve("tmp");
    Files.createDirectories(tmp);
    Files.createDirectories(publishDir.resolve("stage"));
    Files.createDirectories(livePlacesRoot());
    return tmp;
  }

  private void deleteTree(Path root) {
    if (root == null || !Files.exists(root)) return;
    try (Stream<Path> paths = Files.walk(root)) {
      paths.sorted(Comparator.reverseOrder()).forEach(path -> {
        try {
          Files.deleteIfExists(path);
        } catch (IOException error) {
          log.warn("Could not remove {}", path.getFileName());
        }
      });
    } catch (IOException error) {
      log.warn("Could not remove {}", root.getFileName());
    }
  }

  private String runNode(List<String> command, String stdin, Path directory, Path brandEditRoot)
      throws IOException {
    ProcessBuilder builder = new ProcessBuilder(command).directory(directory.toFile());
    if (brandEditRoot != null) {
      builder.environment().put("BRAND_EDIT_ROOT", brandEditRoot.toAbsolutePath().normalize().toString());
    }
    Process process = builder.start();
    StringBuilder errors = new StringBuilder();
    Thread drain =
        Thread.startVirtualThread(
            () -> {
              try {
                errors.append(new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8));
              } catch (IOException ignored) {
                // The process result is what the caller sees.
              }
            });
    try (OutputStream out = process.getOutputStream()) {
      if (stdin != null) out.write(stdin.getBytes(StandardCharsets.UTF_8));
    }
    String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    boolean finished;
    try {
      finished = process.waitFor(20, TimeUnit.SECONDS);
    } catch (InterruptedException error) {
      Thread.currentThread().interrupt();
      process.destroyForcibly();
      throw new IOException("Brand editor was interrupted");
    }
    try {
      drain.join(2000);
    } catch (InterruptedException error) {
      Thread.currentThread().interrupt();
    }
    if (!finished) {
      process.destroyForcibly();
      throw new IOException("Brand editor took too long");
    }
    if (process.exitValue() != 0) {
      log.warn("node exited {}: {}", process.exitValue(), errors.toString().trim());
      throw new IOException("Brand editor failed");
    }
    return output;
  }

  private static boolean safeSlug(String slug) {
    return slug != null && slug.matches("[a-z0-9-]{2,40}");
  }

  static String brandSource(String documentJson) {
    return "window.BRAND = " + documentJson + ";\n";
  }

  private static String source(String slug, BusinessService.Draft draft) {
    BusinessService.Kind kind = draft.kind();
    String address = draft.street() + ", " + draft.city();
    String query = URLEncoder.encode(address, StandardCharsets.UTF_8);
    String phone = draft.phone();
    String tel = phone.replaceAll("[^0-9+]", "");
    String call =
        tel.isBlank()
            ? ""
            : """
              {
                    id: "call",
                    label: "Anrufen",
                    hint: %s,
                    href: %s
                  }
            """
                .formatted(js(phone), js("tel:" + tel));
    String layout =
        "cafe".equals(kind.id()) || "restaurant".equals(kind.id()) || "bar".equals(kind.id())
            ? "dining"
            : "";
    return """
        window.BRAND = {
          id: %s,
          layout: %s,
          name: %s,
          kicker: %s,
          wordmark: %s,
          place: %s,
          address: %s,
          directionsUrl: %s,
          profile: {
            index: false,
            schemaType: %s,
            priceRange: %s,
            telephone: %s,
            servesCuisine: %s,
            description: %s,
            publicAbout: %s,
            address: {
              streetAddress: %s,
              addressLocality: %s,
              addressCountry: "DE"
            }
          },
          headline: %s,
          lede: %s,
          about: %s,
          colors: {
            bg: "#efe6dc",
            paper: "#fffdfb",
            ink: "#1b1412",
            muted: "#6f625c",
            line: "#eadfd4",
            accent: %s,
            accentStrong: %s
          },
          actions: [%s],
          hours: [],
          facts: [],
          links: [],
          ui: {
            lang: "de",
            open: "Geöffnet",
            closed: "Geschlossen",
            until: "bis",
            opens: "öffnet",
            at: "um",
            today: "heute",
            tomorrow: "morgen",
            now: "Gerade",
            next: "Als Nächstes",
            hours: "Öffnungszeiten",
            about: "Über uns",
            visit: "Besuch",
            close: "Schließen",
            languageLabel: "Sprache",
            publicSite: "Webseite",
            weekdays: ["So", "Mo", "Di", "Mi", "Do", "Fr", "Sa"]
          },
          showEntrySwitch: false,
          allowTimePreview: false
        };
        """
        .formatted(
            js(slug),
            js(layout),
            js(draft.name()),
            js(kind.kicker()),
            js(draft.name()),
            js(draft.city()),
            js(address),
            js("https://www.google.com/maps/search/?api=1&query=" + query),
            js(kind.schemaType()),
            js(kind.priceRange()),
            js(tel.startsWith("+") ? tel : ""),
            kind.cuisine().isBlank() ? "[]" : "[" + js(kind.cuisine()) + "]",
            js(draft.description()),
            js(draft.description()),
            js(draft.street()),
            js(draft.city()),
            js(draft.name()),
            js(draft.description()),
            js(draft.description()),
            js(kind.accent()),
            js(kind.accent()),
            call);
  }

  private static String js(String value) {
    String text = value == null ? "" : value;
    return "\""
        + text
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\r", "")
            .replace("\n", "\\n")
            .replace("<", "\\u003c")
            .replace(">", "\\u003e")
            .replace("\u2028", "\\u2028")
            .replace("\u2029", "\\u2029")
        + "\"";
  }
}
