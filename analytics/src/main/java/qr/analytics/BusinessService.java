package qr.analytics;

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
      Set.of("template", "manage", "desk", "api", "places", "css", "js", "brands", "analytics", "index", "en", "login");

  private final CompanyRepository companies;
  private final AccountRepository accounts;
  private final ManageAuth auth;
  private final BrandPublisher publisher;
  private final BusinessStore store;

  public BusinessService(
      CompanyRepository companies,
      AccountRepository accounts,
      ManageAuth auth,
      BrandPublisher publisher,
      BusinessStore store) {
    this.companies = companies;
    this.accounts = accounts;
    this.auth = auth;
    this.publisher = publisher;
    this.store = store;
  }

  public Result create(Draft raw) {
    Kind kind = Kind.find(raw.kindId());
    if (kind == null) throw new ManageException("Choose a restaurant, café, bar, or barbershop.");
    Draft draft =
        new Draft(
            line(raw.name(), 2, 80, "Enter the business name."),
            kind.id(),
            line(raw.city(), 2, 60, "Enter the city."),
            line(raw.street(), 2, 120, "Enter the street address."),
            phone(raw.phone()),
            line(raw.description(), 10, 400, "Describe the business in one or two sentences."),
            email(raw.email()));
    if (accounts.findByEmail(draft.email()).isPresent()) {
      throw new ManageException("That email already has a sign-in.");
    }
    String slug = uniqueSlug(draft.name());
    String password = auth.randomPassword();
    Path file = null;
    try {
      file = publisher.write(slug, draft);
      store.save(slug, draft, auth.hash(password));
    } catch (DataIntegrityViolationException error) {
      publisher.delete(file);
      throw new ManageException("That business or email is already in use.");
    } catch (IOException error) {
      publisher.delete(file);
      throw new ManageException("The business file could not be written.");
    } catch (RuntimeException error) {
      publisher.delete(file);
      throw error;
    }
    return new Result(slug, draft.name(), draft.email(), password, publisher.publish());
  }

  public Result resetPassword(String slug) {
    if (slug == null || !slug.matches("[a-z0-9-]{2,40}")) throw new ManageException("Unknown business.");
    Company company = companies.findBySlug(slug).orElseThrow(() -> new ManageException("Unknown business."));
    Account owner =
        accounts.findOwner(company.id()).orElseThrow(() -> new ManageException("This business has no owner sign-in."));
    String password = auth.randomPassword();
    accounts.updatePassword(owner.id(), auth.hash(password));
    return new Result(company.slug(), company.name(), owner.email(), password, "");
  }

  private String uniqueSlug(String name) {
    String base = slugify(name);
    if (base.length() < 2 || RESERVED.contains(base)) throw new ManageException("Use a name with letters or numbers.");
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

  private static String email(String value) {
    String text = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    if (!text.matches("[^@\\s]{1,64}@[^@\\s]{1,190}") || text.length() > 200) {
      throw new ManageException("Enter the owner's email.");
    }
    return text;
  }

  public record Draft(
      String name, String kindId, String city, String street, String phone, String description, String email) {
    Kind kind() {
      return Kind.find(kindId);
    }
  }

  public record Result(String slug, String name, String email, String password, String warning) {}

  public record Kind(
      String id, String label, String kicker, String schemaType, String priceRange, String cuisine, String accent) {
    static Kind find(String id) {
      return switch (id == null ? "" : id) {
        case "restaurant" -> new Kind("restaurant", "Restaurant", "Restaurant", "Restaurant", "€€", "Restaurant", "#9a3412");
        case "cafe" -> new Kind("cafe", "Café", "Café", "CafeOrCoffeeShop", "€€", "Café", "#c81018");
        case "bar" -> new Kind("bar", "Bar", "Bar", "BarOrPub", "€€", "", "#1e3a5f");
        case "barbershop" -> new Kind("barbershop", "Barbershop", "Barbershop", "HairSalon", "", "", "#3f3a36");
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
