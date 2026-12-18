package qr.content;

import java.io.IOException;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class BusinessService {
  private static final Set<String> RESERVED =
      Set.of(
          "template",
          "manage",
          "desk",
          "api",
          "places",
          "css",
          "js",
          "brands",
          "analytics",
          "index",
          "en",
          "login",
          "internal",
          "actuator",
          "business",
          // Seeded Linden demo brand — do not recreate via manage.
          "cafe");

  private final CompanyRepository companies;
  private final BrandPublisher publisher;

  public BusinessService(CompanyRepository companies, BrandPublisher publisher) {
    this.companies = companies;
    this.publisher = publisher;
  }

  public Created create(Draft raw) {
    Kind kind = Kind.find(raw.kindId());
    if (kind == null) throw new ManageException("Choose a business type.");
    Draft draft =
        new Draft(
            line(raw.name(), 2, 80, "Enter the business name."),
            kind.id(),
            line(raw.city(), 2, 60, "Enter the city."),
            line(raw.street(), 2, 120, "Enter the street address."),
            phone(raw.phone()),
            line(raw.description(), 10, 400, "Describe the business in one or two sentences."));
    String slug = uniqueSlug(draft.name());
    Path file = null;
    try {
      file = publisher.write(slug, draft);
      companies.insert(slug, draft.name(), draft.kindId(), "Europe/Berlin", "de");
    } catch (DataIntegrityViolationException error) {
      publisher.remove(slug);
      throw new ManageException("That business is already in use.");
    } catch (IOException error) {
      publisher.remove(slug);
      throw new ManageException("The business file could not be written.");
    } catch (RuntimeException error) {
      if (file != null) publisher.remove(slug);
      throw error;
    }
    return new Created(slug, draft.name(), draft.kindId(), "Europe/Berlin", "de", publisher.publish());
  }

  public void delete(String slug) {
    if (slug == null || !slug.matches("[a-z0-9-]{2,40}")) return;
    companies.delete(slug);
    publisher.remove(slug);
    publisher.publish();
  }

  private String uniqueSlug(String name) {
    String base = slugify(name);
    if (base.length() < 2) throw new ManageException("Use a name with letters or numbers.");
    if ("cafe".equals(base)) {
      throw new ManageException("The cafe slug is reserved for the Linden demo. Choose another name.");
    }
    if (RESERVED.contains(base)) throw new ManageException("Use a name with letters or numbers.");
    String slug = base;
    for (int n = 2; n < 20 && taken(slug); n++) {
      slug = base.substring(0, Math.min(base.length(), 36)) + "-" + n;
    }
    if (taken(slug)) throw new ManageException("A business with this name already exists.");
    return slug;
  }

  private boolean taken(String slug) {
    return RESERVED.contains(slug) || companies.findBySlug(slug).isPresent() || publisher.exists(slug);
  }

  private static String slugify(String name) {
    String folded = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    String slug = folded.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    if (slug.length() > 36) slug = slug.substring(0, 36).replaceAll("-$", "");
    return slug;
  }

  static String line(String value, int min, int max, String message) {
    String text = value == null ? "" : value.replaceAll("\\s+", " ").trim();
    if (text.length() < min || text.length() > max || text.chars().anyMatch(ch -> ch < 32)) {
      throw new ManageException(message);
    }
    return text;
  }

  static String phone(String value) {
    String text = value == null ? "" : value.trim();
    long digits = text.chars().filter(Character::isDigit).count();
    if (digits < 6 || digits > 15 || !text.matches("[0-9+() ./-]{6,24}")) {
      throw new ManageException("Enter a phone number.");
    }
    return text;
  }

  public record Draft(String name, String kindId, String city, String street, String phone, String description) {
    Kind kind() {
      return Kind.find(kindId);
    }
  }

  public record Created(
      String slug, String name, String category, String timezone, String locale, String warning) {}

  public record Kind(
      String id, String label, String kicker, String schemaType, String priceRange, String cuisine, String accent) {
    static Kind find(String id) {
      return switch (id == null ? "" : id) {
        case "restaurant" -> new Kind("restaurant", "Restaurant", "Restaurant", "Restaurant", "€€", "Restaurant", "#9a3412");
        case "cafe" -> new Kind("cafe", "Café", "Café", "CafeOrCoffeeShop", "€€", "Café", "#c81018");
        case "bar" -> new Kind("bar", "Bar", "Bar", "BarOrPub", "€€", "", "#1e3a5f");
        case "barbershop" -> new Kind("barbershop", "Barbershop", "Barbershop", "HairSalon", "", "", "#3f3a36");
        case "other" -> new Kind("other", "Other", "", "LocalBusiness", "", "", "#245c46");
        default -> null;
      };
    }
  }

  public static class ManageException extends RuntimeException {
    public ManageException(String message) {
      super(message);
    }
  }
}
