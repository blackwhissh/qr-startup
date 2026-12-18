package qr.desk;

import java.text.Normalizer;
import java.util.Locale;
import org.springframework.stereotype.Service;

@Service
public class BusinessService {
  private final AccountRepository accounts;
  private final ManageAuth auth;
  private final CatalogClient catalog;
  private final AnalyticsClient analytics;

  public BusinessService(
      AccountRepository accounts, ManageAuth auth, CatalogClient catalog, AnalyticsClient analytics) {
    this.accounts = accounts;
    this.auth = auth;
    this.catalog = catalog;
    this.analytics = analytics;
  }

  public Result create(Draft raw) {
    String email = email(raw.email());
    if (accounts.findByEmail(email).isPresent()) {
      throw new ManageException("That email already has a sign-in.");
    }
    if ("cafe".equals(slugify(raw.name()))) {
      throw new ManageException("The cafe slug is reserved for the Linden demo. Choose another name.");
    }
    Draft draft = new Draft(raw.name(), raw.kindId(), raw.city(), raw.street(), raw.phone(), raw.description(), email);
    CatalogClient.Created created = catalog.create(draft);
    String password = auth.randomPassword();
    try {
      analytics.register(created.slug(), created.name(), created.category(), created.timezone(), created.locale());
      accounts.insertOwner(email, auth.hash(password), created.slug(), created.name());
    } catch (RuntimeException error) {
      catalog.delete(created.slug());
      analytics.delete(created.slug());
      if (error instanceof ManageException manage) throw manage;
      throw new ManageException("The business could not be saved.");
    }
    return new Result(created.slug(), created.name(), email, password, created.warning());
  }

  public Result resetPassword(String slug) {
    if (slug == null || !slug.matches("[a-z0-9-]{2,40}")) throw new ManageException("Unknown business.");
    Company company = catalog.findBySlug(slug).orElseThrow(() -> new ManageException("Unknown business."));
    Account owner =
        accounts.findOwner(company.slug()).orElseThrow(() -> new ManageException("This business has no owner sign-in."));
    String password = auth.randomPassword();
    accounts.updatePassword(owner.id(), auth.hash(password));
    return new Result(company.slug(), company.name(), owner.email(), password, "");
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

  /** Same folding as content create — blocks recreating the seeded Linden slug from desk. */
  static String slugify(String name) {
    String folded = Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    String slug = folded.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    if (slug.length() > 36) slug = slug.substring(0, 36).replaceAll("-$", "");
    return slug;
  }

  public record Draft(
      String name, String kindId, String city, String street, String phone, String description, String email) {}

  public record Result(String slug, String name, String email, String password, String warning) {}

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
