package qr.desk;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class BusinessService {
  private final AccountRepository accounts;
  private final CreateRequestRepository createRequests;
  private final ManageAuth auth;
  private final CatalogClient catalog;
  private final AnalyticsClient analytics;
  private final EntitlementService entitlements;

  public BusinessService(
      AccountRepository accounts,
      CreateRequestRepository createRequests,
      ManageAuth auth,
      CatalogClient catalog,
      AnalyticsClient analytics,
      EntitlementService entitlements) {
    this.accounts = accounts;
    this.createRequests = createRequests;
    this.auth = auth;
    this.catalog = catalog;
    this.analytics = analytics;
    this.entitlements = entitlements;
  }

  public Result create(Draft raw) {
    return create(raw, raw.requestKey());
  }

  public Result create(Draft raw, String requestKeyRaw) {
    String requestKey = normalizeRequestKey(requestKeyRaw);
    CreateRequestRepository.CreateRequest prior = createRequests.find(requestKey).orElse(null);
    if (prior != null && prior.complete() && prior.hasPassword() && prior.hasContent()) {
      return new Result(
          prior.slug(),
          prior.companyName(),
          prior.email(),
          prior.passwordReveal(),
          prior.warning() == null ? "" : prior.warning());
    }

    String email = email(raw.email());
    if (prior != null && !prior.email().equals(email)) {
      throw new ManageException("This create request already belongs to a different owner email.");
    }
    Optional<Account> existingEmail = accounts.findByEmail(email);
    if (existingEmail.isPresent()) {
      Account account = existingEmail.get();
      if (prior == null
          || !prior.hasContent()
          || account.companySlug() == null
          || !account.companySlug().equals(prior.slug())) {
        throw new ManageException("That email already has a sign-in.");
      }
    }
    if ("cafe".equals(slugify(raw.name()))) {
      throw new ManageException("The cafe slug is reserved for the Linden demo. Choose another name.");
    }
    Draft draft =
        new Draft(
            raw.name(),
            raw.kindId(),
            raw.city(),
            raw.street(),
            raw.phone(),
            raw.description(),
            email,
            requestKey);

    if (prior == null) {
      try {
        createRequests.start(requestKey, email);
      } catch (DataIntegrityViolationException error) {
        prior = createRequests.find(requestKey).orElse(null);
        if (prior != null && prior.complete() && prior.hasPassword() && prior.hasContent()) {
          return new Result(
              prior.slug(),
              prior.companyName(),
              prior.email(),
              prior.passwordReveal(),
              prior.warning() == null ? "" : prior.warning());
        }
        if (prior == null) throw new ManageException("The business could not be saved.");
      }
    }

    CatalogClient.Created created = ensureContent(draft, createRequests.find(requestKey).orElse(null));
    createRequests.rememberContent(
        requestKey, created.slug(), created.name(), created.warning() == null ? "" : created.warning());

    String password;
    String passwordHash;
    CreateRequestRepository.CreateRequest afterContent =
        createRequests.find(requestKey).orElseThrow(() -> new ManageException("The business could not be saved."));
    if (afterContent.hasPassword()) {
      password = afterContent.passwordReveal();
      passwordHash = afterContent.passwordHash();
    } else {
      password = auth.randomPassword();
      passwordHash = auth.hash(password);
      createRequests.rememberPassword(requestKey, passwordHash, password);
    }

    try {
      analytics.register(created.slug(), created.name(), created.category(), created.timezone(), created.locale());
      ensureOwner(email, passwordHash, created.slug(), created.name());
      createRequests.markComplete(requestKey);
    } catch (RuntimeException error) {
      // Keep content + create_requests so the same request key can resume after a timeout.
      if (error instanceof ManageException manage) throw manage;
      throw new ManageException("The business could not be saved.");
    }
    return new Result(
        created.slug(),
        created.name(),
        email,
        password,
        created.warning() == null ? "" : created.warning());
  }

  private CatalogClient.Created ensureContent(Draft draft, CreateRequestRepository.CreateRequest prior) {
    if (prior != null && prior.hasContent()) {
      return catalog
          .findBySlug(prior.slug())
          .map(
              company ->
                  new CatalogClient.Created(
                      company.slug(),
                      company.name(),
                      company.category(),
                      company.timezone(),
                      company.locale(),
                      prior.warning() == null ? "" : prior.warning()))
          .orElseGet(() -> catalog.create(draft));
    }
    return catalog.create(draft);
  }

  private void ensureOwner(String email, String passwordHash, String slug, String name) {
    Optional<Account> owner = accounts.findOwner(slug);
    if (owner.isPresent()) {
      accounts.updatePassword(owner.get().id(), passwordHash);
      return;
    }
    Optional<Account> byEmail = accounts.findByEmail(email);
    if (byEmail.isPresent()) {
      Account account = byEmail.get();
      if (account.companySlug() != null && account.companySlug().equals(slug)) {
        accounts.updatePassword(account.id(), passwordHash);
        return;
      }
      throw new ManageException("That email already has a sign-in.");
    }
    accounts.insertOwner(email, passwordHash, slug, name);
    entitlements.startTrialIfMissing(slug);
  }

  public Result finishSignup(Account account, Draft raw, String requestKey) {
    if (account == null || !accounts.verified(account.id())) {
      throw new ManageException("Verify the email before finishing signup.");
    }
    String email = email(account.email());
    Draft draft =
        new Draft(
            raw.name(),
            raw.kindId(),
            raw.city(),
            raw.street(),
            raw.phone(),
            raw.description(),
            email,
            normalizeRequestKey(requestKey));
    if ("cafe".equals(slugify(draft.name()))) {
      throw new ManageException("The cafe slug is reserved for the Linden demo. Choose another name.");
    }
    if (Kind.find(draft.kindId()) == null) {
      throw new ManageException("Choose a business type.");
    }
    CreateRequestRepository.CreateRequest prior = createRequests.find(draft.requestKey()).orElse(null);
    if (prior != null && prior.complete() && prior.hasContent()) {
      accounts.attachCompany(account.id(), prior.slug(), prior.companyName());
      entitlements.startTrialIfMissing(prior.slug());
      return new Result(prior.slug(), prior.companyName(), email, "", prior.warning() == null ? "" : prior.warning());
    }
    if (prior == null) {
      try {
        createRequests.start(draft.requestKey(), email);
      } catch (DataIntegrityViolationException error) {
        prior = createRequests.find(draft.requestKey()).orElse(null);
        if (prior == null) throw new ManageException("The business could not be saved.");
      }
    }
    CatalogClient.Created created = ensureContent(draft, createRequests.find(draft.requestKey()).orElse(null));
    createRequests.rememberContent(
        draft.requestKey(), created.slug(), created.name(), created.warning() == null ? "" : created.warning());
    try {
      analytics.register(created.slug(), created.name(), created.category(), created.timezone(), created.locale());
      accounts.attachCompany(account.id(), created.slug(), created.name());
      entitlements.startTrialIfMissing(created.slug());
      createRequests.markComplete(draft.requestKey());
    } catch (RuntimeException error) {
      if (error instanceof ManageException manage) throw manage;
      throw new ManageException("The business could not be saved.");
    }
    return new Result(
        created.slug(),
        created.name(),
        email,
        "",
        created.warning() == null ? "" : created.warning());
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

  static String normalizeRequestKey(String value) {
    String text = value == null ? "" : value.trim();
    if (text.isEmpty()) {
      return newRequestKey();
    }
    if (!text.matches("[A-Za-z0-9_-]{16,64}")) {
      throw new ManageException("The create request key is invalid.");
    }
    return text;
  }

  static String newRequestKey() {
    return UUID.randomUUID().toString().replace("-", "");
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
      String name,
      String kindId,
      String city,
      String street,
      String phone,
      String description,
      String email,
      String requestKey) {
    public Draft(
        String name, String kindId, String city, String street, String phone, String description, String email) {
      this(name, kindId, city, street, phone, description, email, null);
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
