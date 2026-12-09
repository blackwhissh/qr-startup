package qr.content;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class BrandPublisher {
  private static final Logger log = LoggerFactory.getLogger(BrandPublisher.class);

  private final Path pageDir;

  public BrandPublisher(@Value("${analytics.page-dir}") String pageDir) {
    this.pageDir = Path.of(pageDir).toAbsolutePath().normalize();
  }

  public Path write(String slug, BusinessService.Draft draft) throws IOException {
    Path brands = pageDir.resolve("brands").normalize();
    Path file = brands.resolve(slug + ".js").normalize();
    if (!file.startsWith(brands)) throw new IOException("Brand path is outside the page folder");
    Files.createDirectories(brands);
    Files.writeString(file, source(slug, draft), StandardCharsets.UTF_8);
    return file;
  }

  public boolean exists(String slug) {
    return Files.exists(pageDir.resolve("brands").resolve(slug + ".js"));
  }

  public void remove(String slug) {
    delete(pageDir.resolve("brands").resolve(slug + ".js"));
    Path place = pageDir.resolve("places").resolve(slug).normalize();
    if (!place.startsWith(pageDir.resolve("places"))) return;
    deleteTree(place);
  }

  private void deleteTree(Path root) {
    if (!Files.exists(root)) return;
    try (var paths = Files.walk(root)) {
      paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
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

  public void delete(Path file) {
    if (file == null) return;
    try {
      Files.deleteIfExists(file);
    } catch (IOException error) {
      log.warn("Could not remove {}", file.getFileName());
    }
  }

  public String readProfile(String slug) throws IOException {
    if (!safeSlug(slug)) throw new IOException("Unknown business");
    return runNode(List.of("node", "brand-edit.mjs", "read", slug), null).trim();
  }

  public void applyProfile(String slug, String json) throws IOException {
    if (!safeSlug(slug)) throw new IOException("Unknown business");
    runNode(List.of("node", "brand-edit.mjs", "apply", slug), json);
  }

  public String publish() {
    return rebuild("The sign-in was created, but the public page was not rebuilt.");
  }

  public String rebuild(String failure) {
    try {
      Process process =
          new ProcessBuilder("node", "build-places.mjs")
              .directory(pageDir.toFile())
              .redirectErrorStream(true)
              .start();
      boolean finished = process.waitFor(30, TimeUnit.SECONDS);
      if (!finished) {
        process.destroyForcibly();
        log.warn("build-places.mjs timed out");
        return failure;
      }
      if (process.exitValue() != 0) {
        log.warn("build-places.mjs exited {}", process.exitValue());
        return failure;
      }
      return "";
    } catch (InterruptedException error) {
      Thread.currentThread().interrupt();
      return failure;
    } catch (IOException error) {
      log.warn("Could not run build-places.mjs");
      return failure;
    }
  }

  private String runNode(List<String> command, String stdin) throws IOException {
    Process process = new ProcessBuilder(command).directory(pageDir.toFile()).start();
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
      log.warn("brand-edit.mjs exited {}: {}", process.exitValue(), errors.toString().trim());
      throw new IOException("Brand editor failed");
    }
    return output;
  }

  private static boolean safeSlug(String slug) {
    return slug != null && slug.matches("[a-z0-9-]{2,40}");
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
    return """
        window.BRAND = {
          id: %s,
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
