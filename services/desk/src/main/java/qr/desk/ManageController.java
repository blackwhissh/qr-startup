package qr.desk;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class ManageController {
  private static final String FLASH_SLUG = "flashSlug";
  private static final String FLASH_PASSWORD = "flashPassword";
  private static final String FLASH_RESET = "flashReset";
  private static final String FLASH_WARNING = "flashWarning";
  private static final String EDIT_WARNING = "editWarning";

  private final ManageAuth auth;
  private final BusinessService businesses;
  private final ProfileService profiles;
  private final CatalogClient companies;
  private final AccountRepository accounts;
  private final AccessPolicy access;
  private final MembershipRepository memberships;
  private final AnalyticsClient analytics;
  private final InboxStore inbox;
  private final HandoverStore handovers;
  private final SubscriptionService subscriptions;
  private final CommercialMetrics commercial;
  private final OnboardingStore onboarding;
  private final RecoveryService recovery;
  private final AccountCloseService closures;
  private final LocationCompare compare;
  private final ReputationStore reputation;
  private final KnowledgeStore knowledge;
  private final ChecklistStore checklists;
  private final EquipmentStore equipment;
  private final ContinuityStore continuity;
  private final QueueStore queue;
  private final SupplierStore suppliers;
  private final RecipeStore recipes;
  private final PosStore receipts;
  private final WasteStore waste;
  private final GroupStore groups;
  private final PromotionStore promotions;
  private final RosterStore roster;
  private final RushStore rush;
  private final OfferStore offers;
  private final NetworkStore network;
  private final BillCheckStore bills;
  private final LoyaltyStore loyalty;
  private final SampleMetricStore samples;
  private final ReviewReplyWriter replies;
  private final String publicOrigin;

  public ManageController(
      ManageAuth auth,
      BusinessService businesses,
      ProfileService profiles,
      CatalogClient companies,
      AccountRepository accounts,
      AccessPolicy access,
      MembershipRepository memberships,
      AnalyticsClient analytics,
      InboxStore inbox,
      HandoverStore handovers,
      SubscriptionService subscriptions,
      CommercialMetrics commercial,
      OnboardingStore onboarding,
      RecoveryService recovery,
      AccountCloseService closures,
      LocationCompare compare,
      ReputationStore reputation,
      KnowledgeStore knowledge,
      ChecklistStore checklists,
      EquipmentStore equipment,
      ContinuityStore continuity,
      QueueStore queue,
      SupplierStore suppliers,
      RecipeStore recipes,
      PosStore receipts,
      WasteStore waste,
      GroupStore groups,
      PromotionStore promotions,
      RosterStore roster,
      RushStore rush,
      OfferStore offers,
      NetworkStore network,
      BillCheckStore bills,
      LoyaltyStore loyalty,
      SampleMetricStore samples,
      ReviewReplyWriter replies,
      @org.springframework.beans.factory.annotation.Value("${karte.public-origin:}") String publicOrigin) {
    this.auth = auth;
    this.businesses = businesses;
    this.profiles = profiles;
    this.companies = companies;
    this.accounts = accounts;
    this.access = access;
    this.memberships = memberships;
    this.analytics = analytics;
    this.inbox = inbox;
    this.handovers = handovers;
    this.subscriptions = subscriptions;
    this.commercial = commercial;
    this.onboarding = onboarding;
    this.recovery = recovery;
    this.closures = closures;
    this.compare = compare;
    this.reputation = reputation;
    this.knowledge = knowledge;
    this.checklists = checklists;
    this.equipment = equipment;
    this.continuity = continuity;
    this.queue = queue;
    this.suppliers = suppliers;
    this.recipes = recipes;
    this.receipts = receipts;
    this.waste = waste;
    this.groups = groups;
    this.promotions = promotions;
    this.roster = roster;
    this.rush = rush;
    this.offers = offers;
    this.network = network;
    this.bills = bills;
    this.loyalty = loyalty;
    this.samples = samples;
    this.replies = replies;
    this.publicOrigin = publicOrigin == null ? "" : publicOrigin.trim();
  }

  @GetMapping("/manage/login")
  public String loginAlias() {
    return "redirect:/manage";
  }

  @GetMapping("/manage")
  public ResponseEntity<String> home(HttpServletRequest request, @RequestParam(required = false) String error) {
    Account account = auth.current(request);
    if (account == null) {
      String message = "1".equals(error) ? "Email or password is wrong." : "locked".equals(error) ? "Too many attempts. Wait a few minutes." : "";
      return page(ManagePages.login(auth.csrf(request), message));
    }
    if (!account.operator()) {
      var progress = onboarding.find(account.id());
      if (progress.isPresent() && !"done".equals(progress.get().step())) {
        return ResponseEntity.status(303).header("Location", "/manage/onboarding").cacheControl(CacheControl.noStore()).build();
      }
      String chosen = request.getParameter("slug");
      if (chosen == null || chosen.isBlank()) chosen = access.primarySlug(account);
      chosen = chosen.trim();
      if (!access.allows(account, chosen, AccessPolicy.Capability.VIEW)) {
        return ResponseEntity.status(403).build();
      }
      String name = chosen;
      try {
        name = companies.findBySlug(chosen).map(Company::name).orElse(memberships.locationName(chosen));
      } catch (RuntimeException ignored) {
        name = memberships.locationName(chosen);
      }
      Account scoped =
          new Account(
              account.id(),
              account.email(),
              account.passwordHash(),
              account.role(),
              account.companyId(),
              chosen,
              name,
              account.sessionVersion());
      java.util.ArrayList<ManagePages.LocationLink> links = new java.util.ArrayList<>();
      for (String location : access.slugs(account)) {
        String label = location;
        try {
          label = companies.findBySlug(location).map(Company::name).orElse(memberships.locationName(location));
        } catch (RuntimeException ignored) {
          label = memberships.locationName(location);
        }
        links.add(new ManagePages.LocationLink(location, label));
      }
      return page(ManagePages.owner(scoped, auth.csrf(request), links));
    }
    List<ManagePages.BusinessRow> rows =
        companies.list().stream()
            .map(
                company -> {
                  String email = accounts.findOwner(company.slug()).map(Account::email).orElse("");
                  return new ManagePages.BusinessRow(company.slug(), company.name(), label(company.category()), email);
                })
            .toList();
    return page(ManagePages.operator(auth.csrf(request), "", null, BusinessService.newRequestKey(), rows));
  }

  @PostMapping("/manage/login")
  public ResponseEntity<String> login(
      HttpServletRequest request, @RequestParam(defaultValue = "") String email, @RequestParam(defaultValue = "") String password) {
    if (!auth.csrfOk(request)) return page(ManagePages.login(auth.csrf(request), "The form expired. Try again."));
    String message = auth.login(request, email, password);
    if (!message.isEmpty()) {
      String code = message.startsWith("Too many") ? "locked" : "1";
      return ResponseEntity.status(303).header("Location", "/manage?error=" + code).cacheControl(CacheControl.noStore()).build();
    }
    return ResponseEntity.status(303).header("Location", "/manage").cacheControl(CacheControl.noStore()).build();
  }

  @PostMapping("/manage/logout")
  public ResponseEntity<String> logout(HttpServletRequest request) {
    if (auth.csrfOk(request)) auth.logout(request);
    return ResponseEntity.status(303).header("Location", "/manage").cacheControl(CacheControl.noStore()).build();
  }

  @PostMapping("/manage/businesses")
  public ResponseEntity<String> create(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String name,
      @RequestParam(defaultValue = "") String kind,
      @RequestParam(defaultValue = "") String city,
      @RequestParam(defaultValue = "") String street,
      @RequestParam(defaultValue = "") String phone,
      @RequestParam(defaultValue = "") String description,
      @RequestParam(defaultValue = "") String email,
      @RequestParam(defaultValue = "") String requestKey) {
    Account account = auth.current(request);
    if (account == null || !account.operator()) return ResponseEntity.status(403).build();
    String key = requestKey == null || requestKey.isBlank() ? BusinessService.newRequestKey() : requestKey.trim();
    BusinessService.Draft draft =
        new BusinessService.Draft(name, kind, city, street, phone, description, email, key);
    if (!auth.csrfOk(request)) return operatorAgain(request, "The form expired. Try again.", draft);
    try {
      BusinessService.Result result = businesses.create(draft);
      flash(request, result, false);
      return ResponseEntity.status(303).header("Location", "/manage/created").cacheControl(CacheControl.noStore()).build();
    } catch (BusinessService.ManageException error) {
      return operatorAgain(request, error.getMessage(), draft);
    }
  }

  @PostMapping("/manage/password")
  public ResponseEntity<String> reset(HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    Account account = auth.current(request);
    if (account == null || !account.operator()) return ResponseEntity.status(403).build();
    if (!auth.csrfOk(request)) return operatorAgain(request, "The form expired. Try again.", null);
    try {
      BusinessService.Result result = businesses.resetPassword(slug);
      flash(request, result, true);
      return ResponseEntity.status(303).header("Location", "/manage/created").cacheControl(CacheControl.noStore()).build();
    } catch (BusinessService.ManageException error) {
      return operatorAgain(request, error.getMessage(), null);
    }
  }

  @GetMapping("/manage/edit")
  public ResponseEntity<String> edit(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug, @RequestParam(required = false) String saved) {
    try {
      Company company = editable(request, slug);
      String warning = takeWarning(request, saved);
      if ("draft".equals(saved) && (warning == null || warning.isBlank())) {
        warning = "";
      }
      java.util.List<CatalogClient.RevisionSummary> history;
      try {
        history = profiles.history(company.slug());
      } catch (BusinessService.ManageException ignored) {
        history = java.util.List.of();
      }
      boolean published = "1".equals(saved);
      boolean draftNotice = !published && ("draft".equals(saved) || profiles.hasDraft(company.slug()));
      return page(
          ManagePages.editor(
              auth.csrf(request),
              company,
              profiles.load(company.slug()),
              "",
              published,
              draftNotice,
              warning,
              history));
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/edit")
  public ResponseEntity<String> saveEdit(HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    Company company;
    try {
      company = editable(request, slug);
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
    if (!auth.csrfOk(request)) {
      return page(
          ManagePages.editor(
              auth.csrf(request), company, profiles.draft(request), "The form expired. Try again.", false, ""));
    }
    try {
      String warning = profiles.save(company, profiles.clean(request), editorEmail(request));
      request.getSession(true).setAttribute(EDIT_WARNING, warning == null ? "" : warning);
      return ResponseEntity.status(303)
          .header("Location", "/manage/edit?slug=" + company.slug() + "&saved=1")
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (BusinessService.ManageException error) {
      return page(
          ManagePages.editor(auth.csrf(request), company, profiles.draft(request), error.getMessage(), false, ""));
    }
  }

  @PostMapping("/manage/edit/draft")
  public ResponseEntity<String> saveDraft(HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    Company company;
    try {
      company = editable(request, slug);
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
    if (!auth.csrfOk(request)) {
      return page(
          ManagePages.editor(
              auth.csrf(request), company, profiles.draft(request), "The form expired. Try again.", false, ""));
    }
    try {
      profiles.saveDraft(company, profiles.clean(request), editorEmail(request));
      request.getSession(true).setAttribute(EDIT_WARNING, "");
      return ResponseEntity.status(303)
          .header("Location", "/manage/edit?slug=" + company.slug() + "&saved=draft")
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (BusinessService.ManageException error) {
      return page(
          ManagePages.editor(auth.csrf(request), company, profiles.draft(request), error.getMessage(), false, ""));
    }
  }

  @GetMapping("/manage/setup")
  public ResponseEntity<String> setup(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug, @RequestParam(required = false) String saved) {
    try {
      Company company = editable(request, slug);
      String warning = takeWarning(request, saved);
      return page(
          ManagePages.setup(
              auth.csrf(request), company, profiles.load(company.slug()), "", "1".equals(saved), warning));
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/setup/preview")
  public ResponseEntity<String> setupPreview(HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      Company company = editable(request, slug);
      return page(ManagePages.setupPreview(company, profiles.load(company.slug())));
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/setup")
  public ResponseEntity<String> publishSetup(HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    Company company;
    try {
      company = editable(request, slug);
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
    if (!auth.csrfOk(request)) {
      return page(
          ManagePages.setup(
              auth.csrf(request), company, profiles.load(company.slug()), "The form expired. Try again.", false, ""));
    }
    try {
      if (!"EUR".equals(request.getParameter("currency"))) {
        throw new BusinessService.ManageException("Choose Euro (€) as the currency.");
      }
      BrandProfile next = profiles.clean(request);
      if (next.hours() == null || next.hours().isEmpty()) {
        throw new BusinessService.ManageException("Add opening hours before the first publication.");
      }
      if (next.groups() == null || next.groups().isEmpty()) {
        throw new BusinessService.ManageException("Add a menu group and a dish before the first publication.");
      }
      String warning = profiles.save(company, next, editorEmail(request));
      request.getSession(true).setAttribute(EDIT_WARNING, warning == null ? "" : warning);
      return ResponseEntity.status(303)
          .header("Location", "/manage/setup?slug=" + company.slug() + "&saved=1")
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (BusinessService.ManageException error) {
      String message = error.getMessage() == null ? "" : error.getMessage();
      if (!message.startsWith("Publish failed.")) message = "Publish failed. Try again. " + message;
      return page(
          ManagePages.setup(
              auth.csrf(request), company, profiles.draft(request), message, false, ""));
    } catch (RuntimeException error) {
      return page(
          ManagePages.setup(
              auth.csrf(request),
              company,
              profiles.draft(request),
              "Publish failed. Try again.",
              false,
              ""));
    }
  }

  @GetMapping("/manage/passport")
  public ResponseEntity<String> passport(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug, @RequestParam(required = false) String saved) {
    try {
      Company company = editable(request, slug);
      return page(
          ManagePages.passport(
              auth.csrf(request),
              company,
              companies.passport(company.slug()),
              "",
              "1".equals(saved) ? "Approved details are on the guest card and the public page." : ""));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/passport")
  public ResponseEntity<String> savePassport(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String itemId,
      @RequestParam(defaultValue = "") String englishName,
      @RequestParam(defaultValue = "false") boolean approved,
      @RequestParam(defaultValue = "unknown") String gluten,
      @RequestParam(defaultValue = "") String supplier,
      @RequestParam(defaultValue = "") String place,
      @RequestParam(defaultValue = "false") boolean originApproved,
      @RequestParam(defaultValue = "") String expires) {
    if (!auth.csrfOk(request)) {
      return page(ManagePages.note("The form expired. Try again.", auth.csrf(request)));
    }
    try {
      Company company = editable(request, slug);
      Account account = auth.current(request);
      String editor = account == null ? "system" : account.email();
      companies.savePassport(
          company.slug(), itemId, englishName, approved, gluten, supplier, place, originApproved, expires, editor);
      return ResponseEntity.status(303)
          .header("Location", "/manage/passport?slug=" + company.slug() + "&saved=1")
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      try {
        Company company = editable(request, slug);
        return page(ManagePages.passport(auth.csrf(request), company, companies.passport(company.slug()), error.getMessage(), ""));
      } catch (RuntimeException ignored) {
        return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
      }
    }
  }

  @GetMapping("/manage/assist")
  public ResponseEntity<String> assist(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String outage) {
    try {
      Company company = viewable(request, slug);
      String notice = "";
      try {
        if ("1".equals(outage)) throw new BusinessService.ManageException("simulated");
        inbox.sync(company.slug(), analytics.assistRequests(company.slug()));
        inbox.deliverPending(company.slug());
      } catch (BusinessService.ManageException error) {
        inbox.markNotifyFailed(company.slug());
        notice = "The request list could not be refreshed. The saved inbox is unchanged.";
      }
      inbox.escalateOverdue(java.time.Instant.now());
      return page(ManagePages.assist(auth.csrf(request), company, inbox.list(company.slug()), notice));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/assist/claim")
  public ResponseEntity<String> claimAssist(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String requestId) {
    if (!auth.csrfOk(request)) {
      return page(ManagePages.note("The form expired. Try again.", auth.csrf(request)));
    }
    try {
      Company company = viewable(request, slug);
      Account account = auth.current(request);
      inbox.claim(company.slug(), requestId, account.email());
      return ResponseEntity.status(303)
          .header("Location", "/manage/assist?slug=" + company.slug())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/assist/ack")
  public ResponseEntity<String> ackAssist(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String requestId) {
    if (!auth.csrfOk(request)) {
      return page(ManagePages.note("The form expired. Try again.", auth.csrf(request)));
    }
    try {
      Company company = viewable(request, slug);
      inbox.acknowledge(company.slug(), requestId);
      return ResponseEntity.status(303)
          .header("Location", "/manage/assist?slug=" + company.slug())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/assist/resolve")
  public ResponseEntity<String> resolveAssist(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String requestId) {
    if (!auth.csrfOk(request)) {
      return page(ManagePages.note("The form expired. Try again.", auth.csrf(request)));
    }
    try {
      Company company = viewable(request, slug);
      inbox.resolve(company.slug(), requestId);
      return ResponseEntity.status(303)
          .header("Location", "/manage/assist?slug=" + company.slug())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/receipt")
  public ResponseEntity<String> receipt(@RequestParam(defaultValue = "") String token) {
    return inbox
        .receipt(token)
        .map(found -> page(ManagePages.receipt(found)))
        .orElseGet(
            () ->
                ResponseEntity.status(404)
                    .contentType(MediaType.TEXT_HTML)
                    .body(ManagePages.note("This receipt was not found.", "")));
  }

  @GetMapping("/manage/signup")
  public ResponseEntity<String> signupForm(HttpServletRequest request, @RequestParam(defaultValue = "") String lang) {
    return page(ManagePages.signup(auth.csrf(request), "", lang));
  }

  @PostMapping("/manage/signup")
  public ResponseEntity<String> signup(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String email,
      @RequestParam(defaultValue = "") String password,
      @RequestParam(defaultValue = "") String lang) {
    if (!auth.csrfOk(request)) {
      return page(ManagePages.signup(auth.csrf(request), UiCatalog.text(lang, "form.expired"), lang));
    }
    String normalized = email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT);
    if (!normalized.contains("@") || password == null || password.length() < 10) {
      return page(ManagePages.signup(auth.csrf(request), UiCatalog.text(lang, "signup.invalid"), lang));
    }
    if (accounts.findByEmail(normalized).isEmpty()) {
      accounts.insertSignup(normalized, auth.hash(password));
      accounts.findByEmail(normalized).ifPresent(account -> onboarding.start(account.id(), BusinessService.newRequestKey()));
      recovery.requestVerify(normalized, lang);
    }
    return page(ManagePages.signup(auth.csrf(request), UiCatalog.text(lang, "signup.sent"), lang));
  }

  @GetMapping("/manage/onboarding")
  public ResponseEntity<String> onboardingForm(HttpServletRequest request, @RequestParam(defaultValue = "") String lang) {
    Account account = auth.current(request);
    if (account == null) return ResponseEntity.status(303).header("Location", "/manage").build();
    OnboardingStore.Progress progress =
        onboarding.find(account.id()).orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN));
    return page(ManagePages.onboarding(auth.csrf(request), progress, "", lang));
  }

  @PostMapping("/manage/onboarding")
  public ResponseEntity<String> onboardingSave(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String businessType,
      @RequestParam(defaultValue = "") String businessName,
      @RequestParam(defaultValue = "") String city,
      @RequestParam(defaultValue = "") String street,
      @RequestParam(defaultValue = "") String phone,
      @RequestParam(defaultValue = "") String description,
      @RequestParam(defaultValue = "") String menuNote,
      @RequestParam(defaultValue = "") String hoursNote,
      @RequestParam(defaultValue = "") String lang) {
    Account account = auth.current(request);
    if (account == null) return ResponseEntity.status(303).header("Location", "/manage").build();
    if (!auth.csrfOk(request)) {
      return page(
          ManagePages.onboarding(
              auth.csrf(request), onboarding.find(account.id()).orElse(null), UiCatalog.text(lang, "form.expired"), lang));
    }
    OnboardingStore.Progress current =
        onboarding.find(account.id()).orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN));
    try {
      OnboardingStore.Progress next = advance(account, current, businessType, businessName, city, street, phone, description, menuNote, hoursNote);
      onboarding.save(next);
      String nextLang = UiCatalog.lang(lang);
      return ResponseEntity.status(303)
          .header("Location", "/manage/onboarding?lang=" + nextLang)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.onboarding(auth.csrf(request), current, error.getMessage(), lang));
    }
  }

  private OnboardingStore.Progress advance(
      Account account,
      OnboardingStore.Progress current,
      String businessType,
      String businessName,
      String city,
      String street,
      String phone,
      String description,
      String menuNote,
      String hoursNote) {
    return switch (current.step()) {
      case "type" -> copy(current, "profile", businessType, current.businessName(), current.city(), current.street(), current.phone(), current.description(), current.menuNote(), current.hoursNote(), current.organizationSlug());
      case "profile" -> {
        if (businessName.isBlank() || city.isBlank() || description.isBlank()) {
          throw new BusinessService.ManageException("Add the business name, city, and a short description.");
        }
        String phoneText = phone == null ? "" : phone.trim();
        long digits = phoneText.chars().filter(Character::isDigit).count();
        if (digits < 6 || digits > 15 || !phoneText.matches("[0-9+() ./-]{6,24}")) {
          throw new BusinessService.ManageException("Enter a phone number.");
        }
        yield copy(current, "menu", current.businessType(), businessName, city, street, phone, description, current.menuNote(), current.hoursNote(), current.organizationSlug());
      }
      case "menu" -> {
        if (menuNote.isBlank()) throw new BusinessService.ManageException("Add a menu note.");
        yield copy(current, "hours", current.businessType(), current.businessName(), current.city(), current.street(), current.phone(), current.description(), menuNote, current.hoursNote(), current.organizationSlug());
      }
      case "hours" -> {
        if (hoursNote.isBlank()) throw new BusinessService.ManageException("Add the hours.");
        yield copy(current, "trial", current.businessType(), current.businessName(), current.city(), current.street(), current.phone(), current.description(), current.menuNote(), hoursNote, current.organizationSlug());
      }
      case "trial", "done" -> {
        if (current.organizationSlug() != null && !current.organizationSlug().isBlank()) {
          yield copy(current, "done", current.businessType(), current.businessName(), current.city(), current.street(), current.phone(), current.description(), current.menuNote(), current.hoursNote(), current.organizationSlug());
        }
        BusinessService.Result created =
            businesses.finishSignup(
                account,
                new BusinessService.Draft(
                    current.businessName(),
                    current.businessType(),
                    current.city(),
                    current.street(),
                    current.phone(),
                    current.description(),
                    account.email(),
                    current.requestKey()),
                current.requestKey());
        yield copy(current, "done", current.businessType(), current.businessName(), current.city(), current.street(), current.phone(), current.description(), current.menuNote(), current.hoursNote(), created.slug());
      }
      default -> current;
    };
  }

  private static OnboardingStore.Progress copy(
      OnboardingStore.Progress current,
      String step,
      String businessType,
      String businessName,
      String city,
      String street,
      String phone,
      String description,
      String menuNote,
      String hoursNote,
      String organizationSlug) {
    return new OnboardingStore.Progress(
        current.accountId(),
        step,
        businessType,
        businessName,
        city,
        street,
        phone,
        description,
        menuNote,
        hoursNote,
        current.requestKey(),
        organizationSlug);
  }

  @GetMapping("/manage/knowledge")
  public ResponseEntity<String> knowledgePage(HttpServletRequest request, @RequestParam String slug) {
    Account account = auth.current(request);
    if (account == null || (!account.operator() && !access.allows(account, slug, AccessPolicy.Capability.VIEW))) {
      return ResponseEntity.status(403).build();
    }
    boolean editor = account.operator() || access.allows(account, slug, AccessPolicy.Capability.EDIT);
    return page(ManagePages.knowledge(auth.csrf(request), slug, knowledge.visible(slug, editor, System.currentTimeMillis()), editor, ""));
  }

  @PostMapping("/manage/knowledge")
  public ResponseEntity<String> knowledgeDraft(
      HttpServletRequest request,
      @RequestParam String slug,
      @RequestParam String question,
      @RequestParam String answer,
      @RequestParam String source,
      @RequestParam String expires) {
    Account account = auth.current(request);
    if (account == null || (!account.operator() && !access.allows(account, slug, AccessPolicy.Capability.EDIT))) {
      return ResponseEntity.status(403).build();
    }
    if (!auth.csrfOk(request)) {
      return page(ManagePages.knowledge(auth.csrf(request), slug, knowledge.visible(slug, true, System.currentTimeMillis()), true, "Save the draft again."));
    }
    long expiresAt;
    try {
      expiresAt = java.time.LocalDate.parse(expires).plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
    } catch (RuntimeException error) {
      return page(ManagePages.knowledge(auth.csrf(request), slug, knowledge.visible(slug, true, System.currentTimeMillis()), true, "Enter an expiry date."));
    }
    if (question.isBlank() || answer.isBlank() || source.isBlank()) {
      return page(ManagePages.knowledge(auth.csrf(request), slug, knowledge.visible(slug, true, System.currentTimeMillis()), true, "Enter the question, answer, and source."));
    }
    knowledge.saveDraft(slug, question.trim(), answer.trim(), source.trim(), expiresAt);
    return ResponseEntity.status(303).header("Location", "/manage/knowledge?slug=" + slug).cacheControl(CacheControl.noStore()).build();
  }

  @PostMapping("/manage/knowledge/approve")
  public ResponseEntity<String> knowledgeApprove(
      HttpServletRequest request, @RequestParam String slug, @RequestParam long id) {
    Account account = auth.current(request);
    if (account == null || (!account.operator() && !access.allows(account, slug, AccessPolicy.Capability.EDIT))) {
      return ResponseEntity.status(403).build();
    }
    if (auth.csrfOk(request)) knowledge.approve(slug, id);
    return ResponseEntity.status(303).header("Location", "/manage/knowledge?slug=" + slug).cacheControl(CacheControl.noStore()).build();
  }

  @GetMapping("/manage/reputation")
  public ResponseEntity<String> reputationPage(HttpServletRequest request, @RequestParam String slug) {
    Account account = auth.current(request);
    if (account == null || (!account.operator() && !access.allows(account, slug, AccessPolicy.Capability.VIEW))) {
      return ResponseEntity.status(403).build();
    }
    return page(reputationHtml(request, slug));
  }

  @PostMapping("/manage/reputation/draft")
  public ResponseEntity<String> reputationDraft(
      HttpServletRequest request,
      @RequestParam String slug,
      @RequestParam String reviewId,
      @RequestParam(defaultValue = "") String body) {
    Account account = auth.current(request);
    if (account == null || (!account.operator() && !access.allows(account, slug, AccessPolicy.Capability.EDIT))) {
      return ResponseEntity.status(403).build();
    }
    if (!auth.csrfOk(request)) return page(reputationHtml(request, slug));
    String text = body == null ? "" : body.trim();
    if (text.length() > 2000) text = text.substring(0, 2000);
    reputation.saveDraft(slug, reviewId, text);
    return ResponseEntity.status(303)
        .header("Location", "/manage/reputation?slug=" + slug)
        .cacheControl(CacheControl.noStore())
        .build();
  }

  @PostMapping("/manage/reputation/approve")
  public ResponseEntity<String> reputationApprove(
      HttpServletRequest request, @RequestParam String slug, @RequestParam String reviewId) {
    if (!canPostReply(request, slug)) return ResponseEntity.status(403).build();
    if (auth.csrfOk(request)) reputation.approve(slug, reviewId);
    return ResponseEntity.status(303)
        .header("Location", "/manage/reputation?slug=" + slug)
        .cacheControl(CacheControl.noStore())
        .build();
  }

  @PostMapping("/manage/reputation/send")
  public ResponseEntity<String> reputationSend(
      HttpServletRequest request, @RequestParam String slug, @RequestParam String reviewId) {
    if (!canPostReply(request, slug)) return ResponseEntity.status(403).build();
    if (auth.csrfOk(request)) {
      String draft = reputation.draft(slug, reviewId);
      String approved = reputation.approvedBody(slug, reviewId);
      if (!draft.isBlank() && draft.equals(approved) && !reputation.alreadyPosted(slug, reviewId, draft)) {
        replies.write(slug, reviewId, draft);
        reputation.markPosted(slug, reviewId, draft);
      }
    }
    return ResponseEntity.status(303)
        .header("Location", "/manage/reputation?slug=" + slug)
        .cacheControl(CacheControl.noStore())
        .build();
  }

  private boolean canPostReply(HttpServletRequest request, String slug) {
    Account account = auth.current(request);
    if (account == null) return false;
    if (account.operator()) return true;
    if (!access.allows(account, slug, AccessPolicy.Capability.EDIT)) return false;
    String role = memberships.role(account.id(), slug).orElse("");
    return "owner".equals(role) || "admin".equals(role);
  }

  private String reputationHtml(HttpServletRequest request, String slug) {
    Map<String, Object> page = analytics.reviews(slug);
    List<Map<String, String>> rows = new java.util.ArrayList<>();
    Object items = page.get("items");
    if (items instanceof List<?> list) {
      for (Object item : list) {
        if (!(item instanceof Map<?, ?> review)) continue;
        String id = String.valueOf(review.get("reviewId"));
        reputation.noteReview(slug, id);
        Map<String, String> row = new java.util.LinkedHashMap<>();
        row.put("id", id);
        row.put("name", String.valueOf(review.get("reviewerName")));
        row.put("stars", String.valueOf(review.get("stars")));
        row.put("draft", reputation.draft(slug, id));
        rows.add(row);
      }
    }
    String sample =
        rows.size() < 5
            ? "Limited sample: " + rows.size() + (rows.size() == 1 ? " review." : " reviews.")
            : rows.size() + (rows.size() == 1 ? " review." : " reviews.");
    return ManagePages.reputation(auth.csrf(request), slug, sample, reputation.alerts(slug), rows);
  }

  @GetMapping("/manage/google")
  public ResponseEntity<String> google(HttpServletRequest request, @RequestParam String slug) {
    Account account = auth.current(request);
    if (account == null || (!account.operator() && !access.allows(account, slug, AccessPolicy.Capability.EDIT))) {
      return ResponseEntity.status(403).build();
    }
    Map<String, Object> status;
    try {
      status = analytics.googleStatus(slug);
    } catch (RuntimeException error) {
      status = Map.of("connected", false);
    }
    return page(ManagePages.google(auth.csrf(request), slug, status, ""));
  }

  @PostMapping("/manage/google/connect")
  public ResponseEntity<String> googleConnect(
      HttpServletRequest request,
      @RequestParam String slug,
      @RequestParam(defaultValue = "") String accountId,
      @RequestParam String locationId,
      @RequestParam String refreshToken,
      @RequestParam String accessToken) {
    Account account = auth.current(request);
    if (account == null || (!account.operator() && !access.allows(account, slug, AccessPolicy.Capability.EDIT))) {
      return ResponseEntity.status(403).build();
    }
    if (!auth.csrfOk(request)) {
      return page(ManagePages.google(auth.csrf(request), slug, Map.of(), "The form expired. Try again."));
    }
    try {
      analytics.googleConnect(slug, accountId, locationId, refreshToken, accessToken, System.currentTimeMillis() + 60_000L);
      return ResponseEntity.status(303)
          .header("Location", "/manage/google?slug=" + slug)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (RuntimeException error) {
      return page(ManagePages.google(auth.csrf(request), slug, Map.of(), "The Google connection could not be saved."));
    }
  }

  @PostMapping("/manage/google/revoke")
  public ResponseEntity<String> googleRevoke(HttpServletRequest request, @RequestParam String slug) {
    Account account = auth.current(request);
    if (account == null || (!account.operator() && !access.allows(account, slug, AccessPolicy.Capability.EDIT))) {
      return ResponseEntity.status(403).build();
    }
    if (!auth.csrfOk(request)) {
      return page(ManagePages.google(auth.csrf(request), slug, Map.of(), "The form expired. Try again."));
    }
    analytics.googleRevoke(slug);
    return ResponseEntity.status(303)
        .header("Location", "/manage/google?slug=" + slug)
        .cacheControl(CacheControl.noStore())
        .build();
  }

  @GetMapping("/api/locations/compare")
  public ResponseEntity<?> locationCompare(HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(compare.report(auth.current(request), slug));
    } catch (BusinessService.ManageException error) {
      return ResponseEntity.status(403).body(Map.of("message", error.getMessage()));
    }
  }

  @GetMapping("/manage/locations")
  public ResponseEntity<String> locations(HttpServletRequest request) {
    Account account = auth.current(request);
    return page(ManagePages.locations(auth.csrf(request), compare.entitled(account), compare.report(account, "")));
  }

  @GetMapping("/api/account/export")
  public ResponseEntity<?> accountExport(HttpServletRequest request, @RequestParam String slug) {
    try {
      return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(closures.export(auth.current(request), slug));
    } catch (BusinessService.ManageException error) {
      return ResponseEntity.status(403).body(Map.of("message", error.getMessage()));
    }
  }

  @GetMapping("/manage/account")
  public ResponseEntity<String> accountPage(HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    Account account = auth.current(request);
    String chosen = slug;
    if (account != null && !account.operator() && chosen.isBlank()) chosen = access.primarySlug(account);
    try {
      Map<String, Object> exported = closures.export(account, chosen);
      return page(ManagePages.account(auth.csrf(request), chosen, exported, ""));
    } catch (BusinessService.ManageException error) {
      return ResponseEntity.status(403).cacheControl(CacheControl.noStore()).contentType(MediaType.TEXT_HTML).body(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/account/transfer")
  public ResponseEntity<String> accountTransfer(
      HttpServletRequest request, @RequestParam String slug, @RequestParam(defaultValue = "") String email) {
    if (!auth.csrfOk(request)) return ResponseEntity.status(403).build();
    try {
      closures.transfer(auth.current(request), slug, email);
      return ResponseEntity.status(303).header("Location", "/manage/account?slug=" + slug).cacheControl(CacheControl.noStore()).build();
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.account(auth.csrf(request), slug, closures.export(auth.current(request), slug), error.getMessage()));
    }
  }

  @PostMapping("/manage/account/close")
  public ResponseEntity<String> accountClose(HttpServletRequest request, @RequestParam String slug) {
    if (!auth.csrfOk(request)) return ResponseEntity.status(403).build();
    try {
      closures.close(auth.current(request), slug);
      return ResponseEntity.status(303).header("Location", "/manage").cacheControl(CacheControl.noStore()).build();
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.account(auth.csrf(request), slug, closures.export(auth.current(request), slug), error.getMessage()));
    }
  }

  @PostMapping("/manage/account/hold")
  public ResponseEntity<String> accountHold(
      HttpServletRequest request, @RequestParam String slug, @RequestParam(defaultValue = "") String reason) {
    if (!auth.csrfOk(request)) return ResponseEntity.status(403).build();
    try {
      closures.hold(auth.current(request), slug, reason);
      return ResponseEntity.status(303).header("Location", "/manage/account?slug=" + slug).cacheControl(CacheControl.noStore()).build();
    } catch (BusinessService.ManageException error) {
      return ResponseEntity.status(403).build();
    }
  }

  @PostMapping("/manage/account/hold/clear")
  public ResponseEntity<String> accountHoldClear(HttpServletRequest request, @RequestParam String slug) {
    if (!auth.csrfOk(request)) return ResponseEntity.status(403).build();
    try {
      closures.clearHold(auth.current(request), slug);
      return ResponseEntity.status(303).header("Location", "/manage/account?slug=" + slug).cacheControl(CacheControl.noStore()).build();
    } catch (BusinessService.ManageException error) {
      return ResponseEntity.status(403).build();
    }
  }

  @GetMapping("/manage/metrics")
  public ResponseEntity<String> metrics(
      HttpServletRequest request, @RequestParam(required = false) Long cost) {
    Account account = auth.current(request);
    if (account == null || !account.operator()) return ResponseEntity.status(403).build();
    return page(ManagePages.metrics(auth.csrf(request), commercial.report(cost)));
  }

  @GetMapping("/manage/billing")
  public ResponseEntity<String> billing(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      Company company = viewable(request, slug);
      Account account = auth.current(request);
      if (account != null
          && !account.operator()
          && !access.allows(account, company.slug(), AccessPolicy.Capability.BILLING)) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
      }
      return page(ManagePages.billing(auth.csrf(request), company, subscriptions.invoices(company.slug())));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/radar")
  public ResponseEntity<String> radar(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      Company company = viewable(request, slug);
      refreshInbox(company.slug());
      return page(ManagePages.radar(auth.csrf(request), company, radarAlerts(company.slug())));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/margins")
  public ResponseEntity<String> marginsPage(HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      Company company = editable(request, slug);
      return page(marginPage(request, company));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/margins")
  public ResponseEntity<String> marginsSave(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String dish,
      @RequestParam(defaultValue = "") String ingredient,
      @RequestParam(defaultValue = "") String quantity,
      @RequestParam(defaultValue = "") String unit) {
    try {
      Company company = editable(request, slug);
      if (auth.csrfOk(request)) {
        String name = publishedDishName(company.slug(), dish);
        if (name != null) recipes.add(company.slug(), dish, name, ingredient, quantity, unit);
      }
      return ResponseEntity.status(303)
          .header("Location", "/manage/margins?slug=" + company.slug())
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/margins/approve")
  public ResponseEntity<String> marginsApprove(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String dish) {
    try {
      Company company = editable(request, slug);
      if (auth.csrfOk(request)) recipes.approve(company.slug(), dish);
      return ResponseEntity.status(303)
          .header("Location", "/manage/margins?slug=" + company.slug())
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  private String marginPage(HttpServletRequest request, Company company) {
    java.util.Map<String, String> prices = new java.util.LinkedHashMap<>();
    BrandProfile profile = profiles.publishedProfile(company.slug());
    if (profile.groups() != null) {
      for (BrandProfile.MenuGroup group : profile.groups()) {
        if (group.items() == null) continue;
        for (BrandProfile.Dish dish : group.items()) prices.put(dish.id(), dish.price());
      }
    }
    return ManagePages.margins(
        auth.csrf(request),
        company.slug(),
        recipes.lines(company.slug()),
        recipes.estimates(company.slug(), prices, suppliers.confirmed(company.slug())));
  }

  private String publishedDishName(String slug, String dishId) {
    BrandProfile profile = profiles.publishedProfile(slug);
    if (profile.groups() == null) return null;
    for (BrandProfile.MenuGroup group : profile.groups()) {
      if (group.items() == null) continue;
      for (BrandProfile.Dish dish : group.items()) {
        if (dish.id().equals(dishId)) return dish.name();
      }
    }
    return null;
  }

  @GetMapping("/manage/suppliers")
  public ResponseEntity<String> suppliersPage(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      HttpSession session = request.getSession(false);
      String notice = "";
      if (session != null && session.getAttribute("supplierNotice") instanceof String stored) {
        notice = stored;
        session.removeAttribute("supplierNotice");
      }
      return page(
          ManagePages.suppliers(
              auth.csrf(request), chosen, suppliers.confirmed(chosen), suppliers.pending(chosen), notice));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/suppliers/import")
  public ResponseEntity<String> suppliersImport(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String sample) {
    try {
      String chosen = supplierSlug(request, slug);
      String notice = "";
      if (auth.csrfOk(request)) {
        notice = suppliers.importSample(chosen, sample) ? "Sample imported." : "Duplicate import had no effect.";
        request.getSession(true).setAttribute("supplierNotice", notice);
      }
      return ResponseEntity.status(303)
          .header("Location", "/manage/suppliers?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/suppliers/confirm")
  public ResponseEntity<String> suppliersConfirm(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "0") long id,
      @RequestParam(defaultValue = "") String unit) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) suppliers.confirm(chosen, id, unit);
      return ResponseEntity.status(303)
          .header("Location", "/manage/suppliers?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/promotion")
  public ResponseEntity<String> promotionDesk(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      return page(
          ManagePages.promotionDesk(
              auth.csrf(request), chosen, promotions.current(chosen), promotions.counts(chosen)));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/promotion")
  public ResponseEntity<String> promotionSave(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String title,
      @RequestParam(defaultValue = "") String offer,
      @RequestParam(defaultValue = "") String ends,
      @RequestParam(defaultValue = "") String fallback,
      @RequestParam(defaultValue = "") String campaign) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) {
        long endsAt = java.time.Instant.parse(ends.trim()).toEpochMilli();
        promotions.save(chosen, title, offer, endsAt, fallback, campaign);
      }
      return ResponseEntity.status(303)
          .header("Location", "/manage/promotion?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (RuntimeException error) {
      return page(ManagePages.note("Use an end time such as 2026-12-31T18:00:00Z.", auth.csrf(request)));
    }
  }

  @PostMapping("/manage/promotion/redeem")
  public ResponseEntity<String> promotionRedeem(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String code) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) promotions.redeem(chosen, code);
      return ResponseEntity.status(303)
          .header("Location", "/manage/promotion?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/promo/{slug}")
  public ResponseEntity<String> promotionGuest(
      @PathVariable String slug, @RequestParam(defaultValue = "") String placement) {
    PromotionStore.Campaign campaign = promotions.current(slug);
    if (!promotions.active(campaign, System.currentTimeMillis())) {
      return ResponseEntity.status(303)
          .header("Location", promotions.fallback(slug))
          .cacheControl(CacheControl.noStore())
          .build();
    }
    String code = promotions.open(slug, placement);
    return page(ManagePages.promotionGuest(campaign, code));
  }

  @GetMapping("/manage/response")
  public ResponseEntity<String> responseDesk(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      samples.loadResponse(chosen);
      return page(ManagePages.responseDesk(auth.csrf(request), chosen, samples.response(chosen)));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/retention")
  public ResponseEntity<String> retentionDesk(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      samples.loadRetention(chosen);
      return page(ManagePages.retentionDesk(auth.csrf(request), chosen, samples.retention(chosen)));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/review-check")
  public ResponseEntity<String> reviewCheckDesk(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      samples.loadReview(chosen);
      return page(ManagePages.reviewCheckDesk(auth.csrf(request), chosen, samples.review(chosen)));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/loyalty")
  public ResponseEntity<String> loyaltyDesk(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      loyalty.loadSample(chosen);
      return page(ManagePages.loyaltyDesk(auth.csrf(request), chosen, loyalty.samples(chosen)));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/loyalty/sample")
  public ResponseEntity<String> loyaltySample(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) loyalty.loadSample(chosen);
      return ResponseEntity.status(303)
          .header("Location", "/manage/loyalty?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/wallet/{slug}")
  public ResponseEntity<String> walletGuest(@PathVariable String slug) {
    if (!slug.matches("[a-z0-9-]{2,40}")) return ResponseEntity.status(404).build();
    return page(ManagePages.loyaltyGuest(slug, null, ""));
  }

  @PostMapping("/wallet/{slug}/opt-in")
  public ResponseEntity<String> walletOptIn(@PathVariable String slug) {
    if (!slug.matches("[a-z0-9-]{2,40}")) return ResponseEntity.status(404).build();
    String token = loyalty.optIn(slug);
    return page(ManagePages.loyaltyGuest(slug, loyalty.wallet(slug, token), "Wallet opened."));
  }

  @PostMapping("/wallet/{slug}/visit")
  public ResponseEntity<String> walletVisit(
      @PathVariable String slug, @RequestParam(defaultValue = "") String token) {
    if (!slug.matches("[a-z0-9-]{2,40}")) return ResponseEntity.status(404).build();
    boolean counted = loyalty.visit(slug, token);
    LoyaltyStore.Wallet wallet = loyalty.wallet(slug, token);
    return page(
        ManagePages.loyaltyGuest(
            slug, wallet, counted ? "Visit counted." : "Visit not counted."));
  }

  @PostMapping("/wallet/{slug}/redeem")
  public ResponseEntity<String> walletRedeem(
      @PathVariable String slug, @RequestParam(defaultValue = "") String token) {
    if (!slug.matches("[a-z0-9-]{2,40}")) return ResponseEntity.status(404).build();
    boolean redeemed = loyalty.redeem(slug, token);
    return page(
        ManagePages.loyaltyGuest(
            slug, loyalty.wallet(slug, token), redeemed ? "Reward redeemed." : "Reward not redeemed."));
  }

  @GetMapping("/manage/bill-check")
  public ResponseEntity<String> billDesk(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      bills.loadSample(chosen);
      return page(
          ManagePages.billDesk(
              auth.csrf(request),
              chosen,
              bills.exposed(chosen),
              bills.receipts(chosen),
              bills.disputes(chosen),
              bills.rate(chosen)));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/bill-check/sample")
  public ResponseEntity<String> billSample(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    return billRedirect(request, slug, bills::loadSample);
  }

  @PostMapping("/manage/bill-check/expose")
  public ResponseEntity<String> billExpose(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "0") String exposed) {
    return billRedirect(request, slug, chosen -> bills.expose(chosen, "1".equals(exposed)));
  }

  @PostMapping("/manage/bill-check/correct")
  public ResponseEntity<String> billCorrect(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String code) {
    return billRedirect(request, slug, chosen -> bills.correct(chosen, code));
  }

  private ResponseEntity<String> billRedirect(
      HttpServletRequest request, String slug, java.util.function.Consumer<String> action) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) action.accept(chosen);
      return ResponseEntity.status(303)
          .header("Location", "/manage/bill-check?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/bill/{slug}")
  public ResponseEntity<String> billGuest(@PathVariable String slug) {
    if (!slug.matches("[a-z0-9-]{2,40}")) return ResponseEntity.status(404).build();
    String message = bills.exposed(slug) ? "" : "Comparison is hidden for this location.";
    return page(ManagePages.billGuest(slug, null, message));
  }

  @PostMapping("/bill/{slug}")
  public ResponseEntity<String> billCompare(
      @PathVariable String slug, @RequestParam(defaultValue = "") String code) {
    if (!slug.matches("[a-z0-9-]{2,40}")) return ResponseEntity.status(404).build();
    if (!bills.exposed(slug)) {
      return page(ManagePages.billGuest(slug, null, "Comparison is hidden for this location."));
    }
    BillCheckStore.Receipt receipt = bills.find(slug, code);
    if (receipt == null) return page(ManagePages.billGuest(slug, null, "That receipt was not found."));
    return page(ManagePages.billGuest(slug, receipt, ""));
  }

  @PostMapping("/bill/{slug}/dispute")
  public ResponseEntity<String> billDispute(
      @PathVariable String slug,
      @RequestParam(defaultValue = "") String code,
      @RequestParam(defaultValue = "") String note) {
    if (!slug.matches("[a-z0-9-]{2,40}")) return ResponseEntity.status(404).build();
    boolean saved = bills.dispute(slug, code, note);
    return page(
        ManagePages.billGuest(
            slug, null, saved ? "Correction request saved." : "Comparison is hidden or the receipt was not found."));
  }

  @GetMapping("/manage/network")
  public ResponseEntity<String> networkDesk(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      network.loadSample(chosen, chosen);
      return page(ManagePages.networkDesk(auth.csrf(request), chosen, network.current(chosen)));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/network/sample")
  public ResponseEntity<String> networkSample(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) network.loadSample(chosen, chosen);
      return ResponseEntity.status(303)
          .header("Location", "/manage/network?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/network")
  public ResponseEntity<String> networkSave(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String name,
      @RequestParam(defaultValue = "") String opt) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) network.save(chosen, name, "in".equals(opt), false);
      return ResponseEntity.status(303)
          .header("Location", "/manage/network?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/discover")
  public ResponseEntity<String> discoverGuest() {
    return page(ManagePages.discoverGuest(network.discover()));
  }

  @GetMapping("/manage/offer")
  public ResponseEntity<String> offerDesk(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      offers.loadSample(chosen);
      OfferStore.Offer offer = offers.current(chosen);
      return page(ManagePages.offerDesk(auth.csrf(request), chosen, offer, offers.marginCents(offer)));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/offer/sample")
  public ResponseEntity<String> offerSample(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    return offerRedirect(request, slug, offers::loadSample);
  }

  @PostMapping("/manage/offer/review")
  public ResponseEntity<String> offerReview(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    return offerRedirect(request, slug, offers::reviewSafety);
  }

  @PostMapping("/manage/offer/cancel-claim")
  public ResponseEntity<String> offerCancelClaim(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    return offerRedirect(request, slug, chosen -> offers.cancelClaim(chosen));
  }

  @PostMapping("/manage/offer/cancel")
  public ResponseEntity<String> offerCancel(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    return offerRedirect(request, slug, offers::cancelOffer);
  }

  private ResponseEntity<String> offerRedirect(
      HttpServletRequest request, String slug, java.util.function.Consumer<String> action) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) action.accept(chosen);
      return ResponseEntity.status(303)
          .header("Location", "/manage/offer?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/offer/{slug}")
  public ResponseEntity<String> offerGuest(@PathVariable String slug) {
    if (!slug.matches("[a-z0-9-]{2,40}")) return ResponseEntity.status(404).build();
    OfferStore.Offer offer = offers.current(slug);
    if (!offers.visible(offer)) return page(ManagePages.offerGuest(slug, null));
    return page(ManagePages.offerGuest(slug, offer));
  }

  @PostMapping("/offer/{slug}/claim")
  public ResponseEntity<String> offerClaim(@PathVariable String slug) {
    if (!slug.matches("[a-z0-9-]{2,40}")) return ResponseEntity.status(404).build();
    offers.claim(slug);
    return ResponseEntity.status(303)
        .header("Location", "/offer/" + slug)
        .cacheControl(CacheControl.noStore())
        .build();
  }

  @GetMapping("/manage/rush")
  public ResponseEntity<String> rushDesk(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      rush.loadSample(chosen);
      return page(
          ManagePages.rushDesk(auth.csrf(request), chosen, rush.evaluate(chosen), rush.rows(chosen).size()));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/rush/sample")
  public ResponseEntity<String> rushSample(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) rush.loadSample(chosen);
      return ResponseEntity.status(303)
          .header("Location", "/manage/rush?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/roster")
  public ResponseEntity<String> rosterDesk(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      roster.loadSample(chosen);
      return page(ManagePages.rosterDesk(auth.csrf(request), chosen, roster.shifts(chosen), roster.swaps(chosen)));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/roster/sample")
  public ResponseEntity<String> rosterSample(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) roster.loadSample(chosen);
      return ResponseEntity.status(303)
          .header("Location", "/manage/roster?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/roster/swap")
  public ResponseEntity<String> rosterSwap(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String shift,
      @RequestParam(defaultValue = "") String replacement) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) {
        roster.requestSwap(chosen, Long.parseLong(shift.trim()), replacement);
      }
      return ResponseEntity.status(303)
          .header("Location", "/manage/roster?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (RuntimeException error) {
      return page(ManagePages.note("Choose a shift number from this location.", auth.csrf(request)));
    }
  }

  @PostMapping("/manage/roster/approve")
  public ResponseEntity<String> rosterApprove(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String swap) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) roster.approve(chosen, Long.parseLong(swap.trim()));
      return ResponseEntity.status(303)
          .header("Location", "/manage/roster?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (RuntimeException error) {
      return page(ManagePages.note("Choose an open swap from this location.", auth.csrf(request)));
    }
  }

  @GetMapping("/manage/group")
  public ResponseEntity<String> groupDesk(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      HttpSession session = request.getSession(false);
      String link = "";
      if (session != null && session.getAttribute("groupLink") instanceof String stored) {
        link = stored;
        session.removeAttribute("groupLink");
      }
      return page(ManagePages.groupDesk(auth.csrf(request), chosen, link));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/group")
  public ResponseEntity<String> groupOpen(HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) {
        request.getSession(true).setAttribute("groupLink", "/group/" + groups.open(chosen));
      }
      return ResponseEntity.status(303)
          .header("Location", "/manage/group?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/group/revoke")
  public ResponseEntity<String> groupRevoke(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String token) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) groups.revoke(chosen, token);
      return ResponseEntity.status(303)
          .header("Location", "/manage/group?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/group/{token}")
  public ResponseEntity<String> groupGuest(@PathVariable String token) {
    GroupStore.Board board = groups.board(token);
    if (board == null) return ResponseEntity.status(404).body("This group link is no longer available.");
    java.util.List<BrandProfile.Dish> dishes = new java.util.ArrayList<>();
    try {
      BrandProfile published = profiles.publishedProfile(board.slug());
      if (published.groups() != null) {
        for (BrandProfile.MenuGroup group : published.groups()) {
          if (group.items() != null) dishes.addAll(group.items());
        }
      }
    } catch (RuntimeException ignored) {
      dishes = java.util.List.of();
    }
    return page(ManagePages.groupGuest(token, groups.tally(token), dishes));
  }

  @PostMapping("/group/{token}")
  public ResponseEntity<String> groupVote(
      @PathVariable String token,
      @RequestParam(defaultValue = "") String voter,
      @RequestParam(defaultValue = "") String dish) {
    if (groups.board(token) == null) {
      return ResponseEntity.status(404).body("This group link is no longer available.");
    }
    if (!groups.vote(token, voter, dish)) {
      return ResponseEntity.status(400).body("Choose a dish and try the vote again.");
    }
    return ResponseEntity.status(303)
        .header("Location", "/group/" + token)
        .cacheControl(CacheControl.noStore())
        .build();
  }

  @GetMapping("/manage/waste")
  public ResponseEntity<String> wastePage(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      HttpSession session = request.getSession(false);
      String notice = "";
      if (session != null && session.getAttribute("wasteNotice") instanceof String stored) {
        notice = stored;
        session.removeAttribute("wasteNotice");
      }
      return page(
          ManagePages.waste(
              auth.csrf(request), chosen, waste.entries(chosen, suppliers.confirmed(chosen)), notice));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/waste")
  public ResponseEntity<String> wasteSave(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String ingredient,
      @RequestParam(defaultValue = "") String quantity,
      @RequestParam(defaultValue = "") String unit,
      @RequestParam(defaultValue = "") String action) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) {
        boolean saved = waste.log(chosen, ingredient, quantity, unit, action);
        request
            .getSession(true)
            .setAttribute(
                "wasteNotice",
                saved ? "Entry saved." : "Recovery and disposal cannot exceed the logged surplus.");
      }
      return ResponseEntity.status(303)
          .header("Location", "/manage/waste?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/leaks")
  public ResponseEntity<String> leaksPage(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      java.util.Map<String, String> prices = new java.util.LinkedHashMap<>();
      try {
        BrandProfile profile = profiles.publishedProfile(chosen);
        if (profile.groups() != null) {
          for (BrandProfile.MenuGroup group : profile.groups()) {
            if (group.items() == null) continue;
            for (BrandProfile.Dish dish : group.items()) prices.put(dish.id(), dish.price());
          }
        }
      } catch (RuntimeException ignored) {
        prices.clear();
      }
      return page(
          ManagePages.leaks(
              chosen,
              ProfitLeak.scan(
                  chosen,
                  receipts.mapped(chosen),
                  prices,
                  recipes.estimates(chosen, prices, suppliers.confirmed(chosen)))));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/discrepancies")
  public ResponseEntity<String> discrepanciesPage(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      java.util.Map<String, String> prices = new java.util.LinkedHashMap<>();
      try {
        BrandProfile profile = profiles.publishedProfile(chosen);
        if (profile.groups() != null) {
          for (BrandProfile.MenuGroup group : profile.groups()) {
            if (group.items() == null) continue;
            for (BrandProfile.Dish dish : group.items()) prices.put(dish.id(), dish.price());
          }
        }
      } catch (RuntimeException error) {
        return page(ManagePages.note("Published menu is unavailable.", auth.csrf(request)));
      }
      return page(ManagePages.discrepancies(chosen, DiscrepancyCheck.compare(receipts.mapped(chosen), prices)));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/pos")
  public ResponseEntity<String> posPage(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = supplierSlug(request, slug);
      HttpSession session = request.getSession(false);
      String notice = "";
      if (session != null && session.getAttribute("posNotice") instanceof String stored) {
        notice = stored;
        session.removeAttribute("posNotice");
      }
      return page(
          ManagePages.pos(auth.csrf(request), chosen, receipts.mapped(chosen), receipts.unsupported(chosen), notice));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/pos/import")
  public ResponseEntity<String> posImport(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String sample) {
    try {
      String chosen = supplierSlug(request, slug);
      if (auth.csrfOk(request)) {
        PosStore.ImportResult result = receipts.importSample(chosen, sample);
        String notice =
            result.stored() == 0 && result.unsupported() == 0 && result.replayed() > 0
                ? "Replay stored no new receipts."
                : "Imported " + result.stored() + " receipts. Unsupported rows: " + result.unsupported() + ".";
        request.getSession(true).setAttribute("posNotice", notice);
      }
      return ResponseEntity.status(303)
          .header("Location", "/manage/pos?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  private String supplierSlug(HttpServletRequest request, String slug) {
    Account account = auth.current(request);
    if (account == null) throw new BusinessService.ManageException("Sign in required.");
    String chosen = slug == null ? "" : slug.trim();
    if (!account.operator()) {
      String own = access.primarySlug(account);
      if (own.isEmpty()) throw new BusinessService.ManageException("This sign-in is not attached to a business.");
      if (!chosen.isEmpty() && !access.allows(account, chosen, AccessPolicy.Capability.EDIT)) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
      }
      chosen = chosen.isEmpty() ? own : chosen;
      if (!access.allows(account, chosen, AccessPolicy.Capability.EDIT)) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
      }
    } else if (chosen.isEmpty()) {
      throw new BusinessService.ManageException("Choose a business from the list.");
    }
    if (!chosen.matches("[a-z0-9-]{2,40}")) throw new BusinessService.ManageException("Unknown business.");
    return chosen;
  }

  @GetMapping("/queue/{slug}")
  public ResponseEntity<String> queueJoin(@PathVariable String slug) {
    if (!slug.matches("[a-z0-9-]{2,40}")) return ResponseEntity.status(404).build();
    return page(ManagePages.queueJoin(slug));
  }

  @PostMapping("/queue/{slug}/join")
  public ResponseEntity<String> queueJoinPost(@PathVariable String slug) {
    if (!slug.matches("[a-z0-9-]{2,40}")) return ResponseEntity.status(404).build();
    QueueStore.Ticket ticket = queue.join(slug);
    return ResponseEntity.status(303)
        .header("Location", "/queue/" + slug + "/" + ticket.token())
        .cacheControl(CacheControl.noStore())
        .build();
  }

  @GetMapping("/queue/{slug}/{token}")
  public ResponseEntity<String> queueGuest(@PathVariable String slug, @PathVariable String token) {
    if (!slug.matches("[a-z0-9-]{2,40}") || !token.matches("[0-9a-f]{32}")) {
      return ResponseEntity.status(404).build();
    }
    return page(ManagePages.queueGuest(slug, queue.view(slug, token)));
  }

  @PostMapping("/queue/{slug}/{token}/cancel")
  public ResponseEntity<String> queueCancel(@PathVariable String slug, @PathVariable String token) {
    if (!slug.matches("[a-z0-9-]{2,40}") || !token.matches("[0-9a-f]{32}")) {
      return ResponseEntity.status(404).build();
    }
    queue.cancel(slug, token);
    return ResponseEntity.status(303)
        .header("Location", "/queue/" + slug + "/" + token)
        .cacheControl(CacheControl.noStore())
        .build();
  }

  @GetMapping("/manage/queue")
  public ResponseEntity<String> queueStaff(HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      String chosen = continuitySlug(request, slug);
      return page(ManagePages.queueStaff(auth.csrf(request), chosen, queue.waiting(chosen)));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/queue/serve")
  public ResponseEntity<String> queueServe(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String token) {
    try {
      String chosen = continuitySlug(request, slug);
      if (auth.csrfOk(request)) queue.serve(chosen, token);
      return ResponseEntity.status(303)
          .header("Location", "/manage/queue?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/continuity")
  public ResponseEntity<String> continuityPage(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String outage) {
    try {
      Account account = auth.current(request);
      String chosen = continuitySlug(request, slug);
      boolean editor = account.operator() || access.allows(account, chosen, AccessPolicy.Capability.EDIT);
      String role = account.operator() ? "operator" : memberships.role(account.id(), chosen).orElse("staff");
      boolean simulated = "1".equals(outage);
      if (!simulated) {
        companies.findBySlug(chosen).orElseThrow(() -> new BusinessService.ManageException("Unknown business."));
      }
      List<ContinuityStore.Procedure> rows = continuity.visible(chosen, editor && !simulated, role);
      return page(
          ManagePages.continuity(
              auth.csrf(request),
              chosen,
              rows,
              editor && !simulated,
              simulated,
              id -> continuity.acknowledged(id, account.id())));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/continuity")
  public ResponseEntity<String> continuityDraft(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String title,
      @RequestParam(defaultValue = "") String body,
      @RequestParam(defaultValue = "") String fallback,
      @RequestParam(defaultValue = "staff") String audience) {
    try {
      String chosen = continuitySlug(request, slug);
      Account account = auth.current(request);
      boolean editor = account.operator() || access.allows(account, chosen, AccessPolicy.Capability.EDIT);
      if (!editor) return ResponseEntity.status(403).build();
      if (auth.csrfOk(request) && !title.isBlank() && !body.isBlank() && !fallback.isBlank()) {
        String role = audience.matches("staff|manager|owner") ? audience : "staff";
        continuity.saveDraft(chosen, title.trim(), body.trim(), fallback.trim(), role);
      }
      return ResponseEntity.status(303)
          .header("Location", "/manage/continuity?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/continuity/approve")
  public ResponseEntity<String> continuityApprove(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug, @RequestParam long id) {
    try {
      String chosen = continuitySlug(request, slug);
      Account account = auth.current(request);
      boolean editor = account.operator() || access.allows(account, chosen, AccessPolicy.Capability.EDIT);
      if (!editor) return ResponseEntity.status(403).build();
      if (auth.csrfOk(request)) continuity.approve(chosen, id);
      return ResponseEntity.status(303)
          .header("Location", "/manage/continuity?slug=" + chosen)
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/continuity/ack")
  public ResponseEntity<String> continuityAck(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam long id,
      @RequestParam(defaultValue = "") String outage) {
    try {
      String chosen = continuitySlug(request, slug);
      Account account = auth.current(request);
      if (auth.csrfOk(request)) continuity.acknowledge(chosen, id, account.id());
      String next = "/manage/continuity?slug=" + chosen + ("1".equals(outage) ? "&outage=1" : "");
      return ResponseEntity.status(303).header("Location", next).cacheControl(CacheControl.noStore()).build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  private String continuitySlug(HttpServletRequest request, String slug) {
    Account account = auth.current(request);
    if (account == null) throw new BusinessService.ManageException("Sign in required.");
    String chosen = slug == null ? "" : slug.trim();
    if (!account.operator()) {
      String own = access.primarySlug(account);
      if (own.isEmpty()) throw new BusinessService.ManageException("This sign-in is not attached to a business.");
      if (!chosen.isEmpty() && !access.allows(account, chosen, AccessPolicy.Capability.HANDOVER)) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
      }
      chosen = chosen.isEmpty() ? own : chosen;
      if (!access.allows(account, chosen, AccessPolicy.Capability.HANDOVER)) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
      }
    } else if (chosen.isEmpty()) {
      throw new BusinessService.ManageException("Choose a business from the list.");
    }
    if (!chosen.matches("[a-z0-9-]{2,40}")) throw new BusinessService.ManageException("Unknown business.");
    return chosen;
  }

  @GetMapping("/equipment/{token}")
  public ResponseEntity<String> publicEquipment(HttpServletRequest request, @PathVariable String token) {
    EquipmentStore.Label label = equipment.findByToken(token);
    Account account = auth.current(request);
    if (label != null
        && account != null
        && (account.operator() || access.allows(account, label.slug(), AccessPolicy.Capability.HANDOVER))) {
      return ResponseEntity.status(303)
          .header("Location", "/manage/equipment?slug=" + label.slug() + "&token=" + label.token())
          .cacheControl(CacheControl.noStore())
          .build();
    }
    return page(ManagePages.publicEquipment());
  }

  @GetMapping("/manage/equipment")
  public ResponseEntity<String> equipmentPage(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String token) {
    try {
      Company company = handoverFor(request, slug);
      return page(
          ManagePages.equipment(
              auth.csrf(request), company.slug(), equipment.labels(company.slug()), equipment.history(company.slug()), token));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/equipment/label")
  public ResponseEntity<String> equipmentLabel(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug, @RequestParam(defaultValue = "") String name) {
    try {
      Company company = handoverFor(request, slug);
      if (auth.csrfOk(request) && !name.isBlank()) equipment.createLabel(company.slug(), name.trim());
      return ResponseEntity.status(303)
          .header("Location", "/manage/equipment?slug=" + company.slug())
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/equipment/report")
  public ResponseEntity<String> equipmentReport(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String token,
      @RequestParam(defaultValue = "") String note,
      @RequestParam(defaultValue = "") String due) {
    try {
      Company company = handoverFor(request, slug);
      if (auth.csrfOk(request) && !note.isBlank()) {
        long dueAt = java.time.LocalDate.parse(due).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
        equipment.report(company.slug(), token, note.trim(), dueAt);
      }
      return ResponseEntity.status(303)
          .header("Location", "/manage/equipment?slug=" + company.slug())
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (RuntimeException error) {
      return page(ManagePages.note("Enter a due date.", auth.csrf(request)));
    }
  }

  @PostMapping("/manage/equipment/resolve")
  public ResponseEntity<String> equipmentResolve(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug, @RequestParam long incidentId) {
    try {
      Company company = handoverFor(request, slug);
      if (auth.csrfOk(request)) equipment.resolve(company.slug(), incidentId);
      return ResponseEntity.status(303)
          .header("Location", "/manage/equipment?slug=" + company.slug())
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/checklist")
  public ResponseEntity<String> checklist(HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      Company company = handoverFor(request, slug);
      ChecklistStore.Checklist list = checklists.generate(company.slug(), company.timezone(), java.time.Instant.now());
      return page(ManagePages.checklist(auth.csrf(request), company, list));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/checklist/done")
  public ResponseEntity<String> checklistDone(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug, @RequestParam long taskId) {
    try {
      Company company = handoverFor(request, slug);
      if (auth.csrfOk(request)) checklists.complete(company.slug(), taskId);
      return ResponseEntity.status(303)
          .header("Location", "/manage/checklist?slug=" + company.slug())
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/handover")
  public ResponseEntity<String> handover(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      Company company = handoverFor(request, slug);
      refreshInbox(company.slug());
      return page(
          ManagePages.handover(
              auth.csrf(request),
              company,
              handovers.list(company.slug()),
              openRequests(company.slug()),
              inbox.list(company.slug()),
              "",
              ""));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/handover")
  public ResponseEntity<String> saveHandover(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String category,
      @RequestParam(defaultValue = "") String responsibility,
      @RequestParam(defaultValue = "") String body,
      @RequestParam(defaultValue = "") String requestId) {
    if (!auth.csrfOk(request)) {
      return page(ManagePages.note("The form expired. Try again.", auth.csrf(request)));
    }
    try {
      Company company = handoverFor(request, slug);
      String chosen = category == null ? "" : category.trim().toLowerCase(java.util.Locale.ROOT);
      String owner = responsibility == null ? "" : responsibility.trim();
      String note = body == null ? "" : body.trim();
      String linked = requestId == null ? "" : requestId.trim();
      if (!HandoverStore.CATEGORIES.contains(chosen)) {
        throw new BusinessService.ManageException("Choose service, stock, equipment, or other.");
      }
      if (owner.isEmpty() || owner.length() > 80) {
        throw new BusinessService.ManageException("Name who is responsible, in 80 characters or fewer.");
      }
      if (note.isEmpty() || note.length() > 280) {
        throw new BusinessService.ManageException("Write a short note, in 280 characters or fewer.");
      }
      if (!linked.isEmpty() && !openRequest(company.slug(), linked)) {
        throw new BusinessService.ManageException("Link an open request from this location, or leave the link empty.");
      }
      Account account = auth.current(request);
      handovers.add(company.slug(), chosen, owner, note, linked, account.email(), java.time.Instant.now());
      return ResponseEntity.status(303)
          .header("Location", "/manage/handover?slug=" + company.slug())
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      try {
        Company company = handoverFor(request, slug);
        return page(
            ManagePages.handover(
                auth.csrf(request),
                company,
                handovers.list(company.slug()),
                openRequests(company.slug()),
                inbox.list(company.slug()),
                error.getMessage(),
                body));
      } catch (RuntimeException ignored) {
        return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
      }
    }
  }

  @PostMapping("/manage/handover/ack")
  public ResponseEntity<String> acknowledgeHandover(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String noteId) {
    if (!auth.csrfOk(request)) {
      return page(ManagePages.note("The form expired. Try again.", auth.csrf(request)));
    }
    try {
      Company company = handoverFor(request, slug);
      Account account = auth.current(request);
      handovers.acknowledge(company.slug(), noteId(noteId), account.email(), java.time.Instant.now());
      return ResponseEntity.status(303)
          .header("Location", "/manage/handover?slug=" + company.slug())
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/handover/resolve")
  public ResponseEntity<String> resolveHandover(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String noteId) {
    if (!auth.csrfOk(request)) {
      return page(ManagePages.note("The form expired. Try again.", auth.csrf(request)));
    }
    try {
      Company company = handoverFor(request, slug);
      handovers.resolve(company.slug(), noteId(noteId));
      return ResponseEntity.status(303)
          .header("Location", "/manage/handover?slug=" + company.slug())
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/assist/retry")
  public ResponseEntity<String> retryAssist(HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    if (!auth.csrfOk(request)) {
      return page(ManagePages.note("The form expired. Try again.", auth.csrf(request)));
    }
    try {
      Company company = viewable(request, slug);
      inbox.retryNotifications(company.slug());
      return ResponseEntity.status(303)
          .header("Location", "/manage/assist?slug=" + company.slug())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/availability")
  public ResponseEntity<String> availability(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(required = false) String saved) {
    try {
      Company company = availableFor(request, slug);
      return page(
          ManagePages.availability(
              auth.csrf(request),
              company,
              companies.liveMenu(company.slug()),
              "",
              "1".equals(saved) ? "The guest card and the public page now show this change." : ""));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/availability")
  public ResponseEntity<String> saveAvailability(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String itemId,
      @RequestParam(defaultValue = "false") boolean available) {
    if (!auth.csrfOk(request)) {
      return page(ManagePages.note("The form expired. Try again.", auth.csrf(request)));
    }
    try {
      Company company = availableFor(request, slug);
      Account account = auth.current(request);
      String editor = account == null ? "system" : account.email();
      companies.setAvailability(company.slug(), itemId, available, editor);
      return ResponseEntity.status(303)
          .header("Location", "/manage/availability?slug=" + company.slug() + "&saved=1")
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      try {
        Company company = availableFor(request, slug);
        return page(
            ManagePages.availability(
                auth.csrf(request), company, companies.liveMenu(company.slug()), error.getMessage(), ""));
      } catch (RuntimeException ignored) {
        return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
      }
    }
  }

  @GetMapping("/manage/placements")
  public ResponseEntity<String> placements(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(required = false) String created) {
    try {
      Company company = editable(request, slug);
      return page(
          ManagePages.placements(
              auth.csrf(request), company, companies.placements(company.slug()), "", created));
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping("/manage/placements")
  public ResponseEntity<String> createPlacement(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String kind,
      @RequestParam(defaultValue = "") String campaign,
      @RequestParam(defaultValue = "") String label) {
    Company company;
    try {
      company = editable(request, slug);
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
    if (!auth.csrfOk(request)) {
      return page(
          ManagePages.placements(
              auth.csrf(request), company, companies.placements(company.slug()), "The form expired. Try again.", ""));
    }
    try {
      CatalogClient.Placement created = companies.createPlacement(company.slug(), kind, campaign, label);
      return ResponseEntity.status(HttpStatus.SEE_OTHER)
          .header("Location", "/manage/placements?slug=" + company.slug() + "&created=" + created.id())
          .build();
    } catch (BusinessService.ManageException error) {
      return page(
          ManagePages.placements(
              auth.csrf(request), company, companies.placements(company.slug()), error.getMessage(), ""));
    }
  }

  @PostMapping("/manage/placements/pause")
  public ResponseEntity<String> pausePlacement(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String id,
      @RequestParam(defaultValue = "true") boolean paused) {
    Company company;
    try {
      company = editable(request, slug);
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
    if (!auth.csrfOk(request)) {
      return page(
          ManagePages.placements(
              auth.csrf(request), company, companies.placements(company.slug()), "The form expired. Try again.", ""));
    }
    try {
      companies.pausePlacement(company.slug(), id, paused);
      return ResponseEntity.status(HttpStatus.SEE_OTHER)
          .header("Location", "/manage/placements?slug=" + company.slug())
          .build();
    } catch (BusinessService.ManageException error) {
      return page(
          ManagePages.placements(
              auth.csrf(request), company, companies.placements(company.slug()), error.getMessage(), ""));
    }
  }

  @PostMapping("/manage/placements/reassign")
  public ResponseEntity<String> reassignPlacement(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String id,
      @RequestParam(defaultValue = "") String kind,
      @RequestParam(defaultValue = "") String campaign,
      @RequestParam(defaultValue = "") String label) {
    Company company;
    try {
      company = editable(request, slug);
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
    if (!auth.csrfOk(request)) {
      return page(
          ManagePages.placements(
              auth.csrf(request), company, companies.placements(company.slug()), "The form expired. Try again.", ""));
    }
    try {
      companies.reassignPlacement(company.slug(), id, kind, campaign, label);
      return ResponseEntity.status(HttpStatus.SEE_OTHER)
          .header("Location", "/manage/placements?slug=" + company.slug())
          .build();
    } catch (BusinessService.ManageException error) {
      return page(
          ManagePages.placements(
              auth.csrf(request), company, companies.placements(company.slug()), error.getMessage(), ""));
    }
  }

  @GetMapping("/manage/suggestions")
  public ResponseEntity<String> suggestions(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      Company company = viewable(request, slug);
      MenuConsultant.Draft draft =
          MenuConsultant.draft(analytics.menuSample(company.slug()), profiles.publishedProfile(company.slug()));
      return page(ManagePages.suggestions(company, draft, ""));
    } catch (BusinessService.ManageException error) {
      try {
        Company company = viewable(request, slug);
        return page(ManagePages.suggestions(company, new MenuConsultant.Draft(true, error.getMessage(), java.util.List.of()), ""));
      } catch (RuntimeException ignored) {
        return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
      }
    }
  }

  @GetMapping("/manage/weekly")
  public ResponseEntity<String> weeklyReport(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    try {
      Company company = viewable(request, slug);
      return page(ManagePages.weekly(company, analytics.weekly(company.slug()), ""));
    } catch (BusinessService.ManageException error) {
      Company company = viewable(request, slug);
      return page(ManagePages.weekly(company, java.util.Map.of(), error.getMessage()));
    }
  }

  @GetMapping("/manage/placements/report")
  public ResponseEntity<String> placementReport(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "28") int days,
      @RequestParam(defaultValue = "") String from,
      @RequestParam(defaultValue = "") String to,
      @RequestParam(defaultValue = "") String campaign,
      @RequestParam(defaultValue = "") String placement) {
    try {
      Company company = viewable(request, slug);
      int span = Math.max(1, Math.min(days, 90));
      java.util.Map<String, Object> report =
          analytics.placementCompare(company.slug(), span, from, to, campaign, placement);
      return page(
          ManagePages.placementReport(
              company, report, span, from, to, campaign, placement, ""));
    } catch (ResponseStatusException error) {
      throw error;
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/placements/print")
  public ResponseEntity<String> printPlacements(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(required = false) List<String> id) {
    try {
      Company company = editable(request, slug);
      List<CatalogClient.Placement> selected = selectedPlacements(company.slug(), id);
      List<ManagePages.PrintCard> cards = new ArrayList<>();
      for (CatalogClient.Placement row : selected) {
        String url = publicCardUrl(request, row.id());
        cards.add(
            new ManagePages.PrintCard(
                row.id(), row.label(), row.campaign(), url, new String(PlacementCards.svg(url, row.label()), StandardCharsets.UTF_8)));
      }
      return page(ManagePages.printCards(auth.csrf(request), company, cards));
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @GetMapping("/manage/placements/{id}/card.svg")
  public ResponseEntity<byte[]> placementSvg(
      HttpServletRequest request, @PathVariable String id, @RequestParam(defaultValue = "") String slug) {
    return cardDownload(request, slug, id, "svg");
  }

  @GetMapping("/manage/placements/{id}/card.png")
  public ResponseEntity<byte[]> placementPng(
      HttpServletRequest request, @PathVariable String id, @RequestParam(defaultValue = "") String slug) {
    return cardDownload(request, slug, id, "png");
  }

  @GetMapping("/manage/prices")
  public ResponseEntity<String> prices(
      HttpServletRequest request, @RequestParam(defaultValue = "") String slug, @RequestParam(required = false) String saved) {
    try {
      Company company = editable(request, slug);
      String warning = takeWarning(request, saved);
      boolean published = "1".equals(saved);
      boolean draft = !published && ("draft".equals(saved) || profiles.hasDraft(company.slug()));
      boolean showStatus = published || draft;
      return page(
          ManagePages.prices(
              auth.csrf(request), company, profiles.load(company.slug()), "", showStatus, draft, warning));
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
  }

  @PostMapping({"/manage/prices", "/manage/prices/draft"})
  public ResponseEntity<String> savePrices(HttpServletRequest request, @RequestParam(defaultValue = "") String slug) {
    Company company;
    try {
      company = editable(request, slug);
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
    boolean draftSave = request.getRequestURI() != null && request.getRequestURI().endsWith("/draft");
    if (!auth.csrfOk(request)) {
      return page(
          ManagePages.prices(
              auth.csrf(request), company, profiles.load(company.slug()), "The form expired. Try again.", false, false, ""));
    }
    try {
      BrandProfile next = profiles.withPrices(profiles.load(company.slug()), request);
      String revision = request.getParameter("revision");
      if (revision != null && !revision.isBlank()) {
        next =
            new BrandProfile(
                next.name(),
                next.description(),
                next.about(),
                next.street(),
                next.postalCode(),
                next.city(),
                next.place(),
                next.phone(),
                next.hours(),
                next.menus(),
                next.groups(),
                next.facts(),
                next.links(),
                Long.parseLong(revision.trim()));
      }
      String warning =
          draftSave
              ? profiles.saveDraft(company, next, editorEmail(request))
              : profiles.save(company, next, editorEmail(request));
      request.getSession(true).setAttribute(EDIT_WARNING, warning == null ? "" : warning);
      return ResponseEntity.status(303)
          .header(
              "Location",
              "/manage/prices?slug=" + company.slug() + "&saved=" + (draftSave ? "draft" : "1"))
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (BusinessService.ManageException | NumberFormatException error) {
      String message =
          error instanceof BusinessService.ManageException manage
              ? manage.getMessage()
              : "Reload the form and try again.";
      return page(
          ManagePages.prices(
              auth.csrf(request), company, profiles.load(company.slug()), message, false, false, ""));
    }
  }

  @PostMapping("/manage/edit/revert")
  public ResponseEntity<String> revertEdit(
      HttpServletRequest request,
      @RequestParam(defaultValue = "") String slug,
      @RequestParam(defaultValue = "") String target) {
    Company company;
    try {
      company = editable(request, slug);
    } catch (BusinessService.ManageException error) {
      return page(ManagePages.note(error.getMessage(), auth.csrf(request)));
    }
    if (!auth.csrfOk(request)) {
      return page(
          ManagePages.editor(
              auth.csrf(request), company, profiles.load(company.slug()), "The form expired. Try again.", false, ""));
    }
    try {
      long revision = Long.parseLong(target.trim());
      Long expected = null;
      String raw = request.getParameter("revision");
      if (raw != null && !raw.isBlank()) expected = Long.parseLong(raw.trim());
      String warning = profiles.revert(company, revision, expected, editorEmail(request));
      request.getSession(true).setAttribute(EDIT_WARNING, warning == null ? "" : warning);
      return ResponseEntity.status(303)
          .header("Location", "/manage/edit?slug=" + company.slug() + "&saved=1")
          .cacheControl(CacheControl.noStore())
          .build();
    } catch (NumberFormatException error) {
      return page(
          ManagePages.editor(
              auth.csrf(request), company, profiles.load(company.slug()), "Choose a save to restore.", false, ""));
    } catch (BusinessService.ManageException error) {
      return page(
          ManagePages.editor(
              auth.csrf(request), company, profiles.load(company.slug()), error.getMessage(), false, ""));
    }
  }

  private String editorEmail(HttpServletRequest request) {
    Account account = auth.current(request);
    return account == null || account.email() == null || account.email().isBlank() ? "system" : account.email();
  }

  @GetMapping("/manage/created")
  public ResponseEntity<String> created(HttpServletRequest request) {
    Account account = auth.current(request);
    if (account == null || !account.operator()) {
      return ResponseEntity.status(303).header("Location", "/manage").cacheControl(CacheControl.noStore()).build();
    }
    HttpSession session = request.getSession(false);
    if (session == null) {
      return ResponseEntity.status(303).header("Location", "/manage").cacheControl(CacheControl.noStore()).build();
    }
    Object slug = session.getAttribute(FLASH_SLUG);
    Object password = session.getAttribute(FLASH_PASSWORD);
    Object warning = session.getAttribute(FLASH_WARNING);
    boolean reset = Boolean.TRUE.equals(session.getAttribute(FLASH_RESET));
    session.removeAttribute(FLASH_SLUG);
    session.removeAttribute(FLASH_PASSWORD);
    session.removeAttribute(FLASH_RESET);
    session.removeAttribute(FLASH_WARNING);
    if (!(slug instanceof String slugText) || !(password instanceof String passwordText)) {
      return ResponseEntity.status(303).header("Location", "/manage").cacheControl(CacheControl.noStore()).build();
    }
    Company company = companies.findBySlug(slugText).orElse(null);
    Account owner = company == null ? null : accounts.findOwner(company.slug()).orElse(null);
    if (company == null || owner == null) {
      return ResponseEntity.status(303).header("Location", "/manage").cacheControl(CacheControl.noStore()).build();
    }
    BusinessService.Result result =
        new BusinessService.Result(
            company.slug(),
            company.name(),
            owner.email(),
            passwordText,
            warning instanceof String text ? text : "");
    return page(ManagePages.created(result, externalBase(request) + "/manage", reset));
  }

  private ResponseEntity<String> operatorAgain(HttpServletRequest request, String error, BusinessService.Draft draft) {
    List<ManagePages.BusinessRow> rows =
        companies.list().stream()
            .map(
                company ->
                    new ManagePages.BusinessRow(
                        company.slug(),
                        company.name(),
                        label(company.category()),
                        accounts.findOwner(company.slug()).map(Account::email).orElse("")))
            .toList();
    String key =
        draft != null && draft.requestKey() != null && !draft.requestKey().isBlank()
            ? draft.requestKey()
            : BusinessService.newRequestKey();
    return page(ManagePages.operator(auth.csrf(request), error, draft, key, rows));
  }

  private ResponseEntity<byte[]> cardDownload(HttpServletRequest request, String slug, String id, String format) {
    Company company;
    try {
      company = editable(request, slug);
    } catch (BusinessService.ManageException error) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
    } catch (ResponseStatusException error) {
      return ResponseEntity.status(error.getStatusCode()).build();
    }
    CatalogClient.Placement placement;
    try {
      placement = ownedPlacement(company.slug(), id);
    } catch (BusinessService.ManageException error) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
    }
    String url = publicCardUrl(request, placement.id());
    if ("png".equals(format)) {
      return ResponseEntity.ok()
          .contentType(MediaType.IMAGE_PNG)
          .header("Content-Disposition", "attachment; filename=\"" + placement.id() + ".png\"")
          .cacheControl(CacheControl.noStore())
          .body(PlacementCards.png(url));
    }
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("image/svg+xml"))
        .header("Content-Disposition", "attachment; filename=\"" + placement.id() + ".svg\"")
        .cacheControl(CacheControl.noStore())
        .body(PlacementCards.svg(url, placement.label()));
  }

  private List<CatalogClient.Placement> selectedPlacements(String slug, List<String> ids) {
    List<CatalogClient.Placement> rows = companies.placements(slug);
    if (ids == null || ids.isEmpty()) return rows;
    List<CatalogClient.Placement> selected = new ArrayList<>();
    for (String id : ids) selected.add(ownedPlacement(rows, id));
    return selected;
  }

  private CatalogClient.Placement ownedPlacement(String slug, String id) {
    return ownedPlacement(companies.placements(slug), id);
  }

  private static CatalogClient.Placement ownedPlacement(List<CatalogClient.Placement> rows, String id) {
    return rows.stream()
        .filter(row -> row.id().equals(id))
        .findFirst()
        .orElseThrow(() -> new BusinessService.ManageException("That print card is not part of this location."));
  }

  private String publicCardUrl(HttpServletRequest request, String id) {
    if (!publicOrigin.isBlank()) {
      String origin = publicOrigin.endsWith("/") ? publicOrigin.substring(0, publicOrigin.length() - 1) : publicOrigin;
      return origin + "/q/" + id;
    }
    String origin = request.getScheme() + "://" + request.getServerName();
    int port = request.getServerPort();
    if (port != 80 && port != 443) origin += ":" + port;
    return origin + "/q/" + id;
  }

  private static long noteId(String raw) {
    try {
      long id = Long.parseLong(raw == null ? "" : raw.trim());
      if (id > 0) return id;
    } catch (NumberFormatException ignored) {
      // Fall through to the same rejection.
    }
    throw new BusinessService.ManageException("Choose a note from this location.");
  }

  private List<ManagePages.RadarAlert> radarAlerts(String slug) {
    List<ManagePages.RadarAlert> alerts = new java.util.ArrayList<>();
    String assist = "/manage/assist?slug=" + slug;
    for (InboxStore.Row request : inbox.list(slug)) {
      if (request.resolved()) continue;
      if (request.escalatedAt() != null) {
        alerts.add(
            new ManagePages.RadarAlert(
                "Overdue request",
                request.kind() + " · " + request.placementId(),
                assist,
                "Open the inbox"));
      }
    }
    for (InboxStore.Row request : inbox.list(slug)) {
      if (request.resolved() || request.escalatedAt() != null) continue;
      alerts.add(
          new ManagePages.RadarAlert(
              "Open request",
              request.kind() + " · " + request.placementId(),
              assist,
              "Open the inbox"));
    }
    for (HandoverStore.Note note : handovers.open(slug)) {
      alerts.add(
          new ManagePages.RadarAlert(
              "Open handover",
              note.category() + " · " + note.body(),
              "/manage/handover?slug=" + slug,
              "Open handover"));
    }
    try {
      for (CatalogClient.MenuItem item : companies.liveMenu(slug)) {
        if (!item.available()) {
          alerts.add(
              new ManagePages.RadarAlert(
                  "Sold out",
                  item.name(),
                  "/manage/availability?slug=" + slug,
                  "Open sold out"));
        }
      }
    } catch (RuntimeException ignored) {
      // Availability alerts stay off when the live menu cannot be read.
    }
    return alerts;
  }

  private Company handoverFor(HttpServletRequest request, String slug) {
    Account account = auth.current(request);
    if (account == null) throw new BusinessService.ManageException("Sign in required.");
    String chosen = slug == null ? "" : slug.trim();
    if (!account.operator()) {
      String own = access.primarySlug(account);
      if (own.isEmpty()) throw new BusinessService.ManageException("This sign-in is not attached to a business.");
      if (!chosen.isEmpty() && !access.allows(account, chosen, AccessPolicy.Capability.HANDOVER)) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
      }
      chosen = chosen.isEmpty() ? own : chosen;
      if (!access.allows(account, chosen, AccessPolicy.Capability.HANDOVER)) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
      }
    } else if (chosen.isEmpty()) {
      throw new BusinessService.ManageException("Choose a business from the list.");
    }
    if (!chosen.matches("[a-z0-9-]{2,40}")) throw new BusinessService.ManageException("Unknown business.");
    return companies.findBySlug(chosen).orElseThrow(() -> new BusinessService.ManageException("Unknown business."));
  }

  private void refreshInbox(String slug) {
    try {
      inbox.sync(slug, analytics.assistRequests(slug));
      inbox.escalateOverdue(java.time.Instant.now());
    } catch (BusinessService.ManageException ignored) {
      // The note page still lists saved requests when the live list cannot refresh.
    }
  }

  private List<InboxStore.Row> openRequests(String slug) {
    return inbox.list(slug).stream().filter(row -> !row.resolved()).toList();
  }

  private boolean openRequest(String slug, String requestId) {
    return openRequests(slug).stream().anyMatch(row -> requestId.equals(row.requestId()));
  }

  private Company availableFor(HttpServletRequest request, String slug) {
    Account account = auth.current(request);
    if (account == null) throw new BusinessService.ManageException("Sign in required.");
    String chosen = slug == null ? "" : slug.trim();
    if (!account.operator()) {
      String own = access.primarySlug(account);
      if (own.isEmpty()) throw new BusinessService.ManageException("This sign-in is not attached to a business.");
      if (!chosen.isEmpty() && !access.allows(account, chosen, AccessPolicy.Capability.AVAILABILITY)) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
      }
      chosen = chosen.isEmpty() ? own : chosen;
      if (!access.allows(account, chosen, AccessPolicy.Capability.AVAILABILITY)) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
      }
    } else if (chosen.isEmpty()) {
      throw new BusinessService.ManageException("Choose a business from the list.");
    }
    if (!chosen.matches("[a-z0-9-]{2,40}")) throw new BusinessService.ManageException("Unknown business.");
    return companies.findBySlug(chosen).orElseThrow(() -> new BusinessService.ManageException("Unknown business."));
  }

  private Company viewable(HttpServletRequest request, String slug) {
    Account account = auth.current(request);
    if (account == null) throw new BusinessService.ManageException("Sign in required.");
    String chosen = slug == null ? "" : slug.trim();
    if (!account.operator()) {
      String own = access.primarySlug(account);
      if (own.isEmpty()) {
        throw new BusinessService.ManageException("This sign-in is not attached to a business.");
      }
      if (!chosen.isEmpty() && !access.allows(account, chosen, AccessPolicy.Capability.VIEW)) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
      }
      chosen = chosen.isEmpty() ? own : chosen;
      if (!access.allows(account, chosen, AccessPolicy.Capability.VIEW)) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
      }
    } else if (chosen.isEmpty()) {
      throw new BusinessService.ManageException("Choose a business from the list.");
    }
    if (!chosen.matches("[a-z0-9-]{2,40}")) throw new BusinessService.ManageException("Unknown business.");
    return companies.findBySlug(chosen).orElseThrow(() -> new BusinessService.ManageException("Unknown business."));
  }

  private Company editable(HttpServletRequest request, String slug) {
    Account account = auth.current(request);
    if (account == null) throw new BusinessService.ManageException("Sign in required.");
    String chosen = slug == null ? "" : slug.trim();
    if (!account.operator()) {
      String own = access.primarySlug(account);
      if (own.isEmpty()) {
        throw new BusinessService.ManageException("This sign-in is not attached to a business.");
      }
      if (!chosen.isEmpty() && !access.allows(account, chosen, AccessPolicy.Capability.EDIT)) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
      }
      chosen = chosen.isEmpty() ? own : chosen;
      if (!access.allows(account, chosen, AccessPolicy.Capability.EDIT)) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
      }
    } else if (chosen.isEmpty()) {
      throw new BusinessService.ManageException("Choose a business from the list.");
    }
    if (!chosen.matches("[a-z0-9-]{2,40}")) throw new BusinessService.ManageException("Unknown business.");
    return companies.findBySlug(chosen).orElseThrow(() -> new BusinessService.ManageException("Unknown business."));
  }

  private static String takeWarning(HttpServletRequest request, String saved) {
    if (!"1".equals(saved) && !"draft".equals(saved)) return "";
    HttpSession session = request.getSession(false);
    if (session == null) return "";
    Object value = session.getAttribute(EDIT_WARNING);
    session.removeAttribute(EDIT_WARNING);
    return value instanceof String text ? text : "";
  }

  private static String label(String category) {
    BusinessService.Kind kind = BusinessService.Kind.find(category);
    return kind == null ? category : kind.label();
  }

  private static void flash(HttpServletRequest request, BusinessService.Result result, boolean reset) {
    HttpSession session = request.getSession(true);
    session.setAttribute(FLASH_SLUG, result.slug());
    session.setAttribute(FLASH_PASSWORD, result.password());
    session.setAttribute(FLASH_RESET, reset);
    session.setAttribute(FLASH_WARNING, result.warning() == null ? "" : result.warning());
  }

  private static ResponseEntity<String> page(String html) {
    return ResponseEntity.ok()
        .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
        .cacheControl(CacheControl.noStore())
        .header("X-Content-Type-Options", "nosniff")
        .header("X-Frame-Options", "DENY")
        .header("Referrer-Policy", "no-referrer")
        .header("Content-Security-Policy", "default-src 'self'; style-src 'self'; form-action 'self'; frame-ancestors 'none'; base-uri 'self'")
        .body(html);
  }

  private static String externalBase(HttpServletRequest request) {
    String remote = request.getRemoteAddr();
    boolean loopback = "127.0.0.1".equals(remote) || "::1".equals(remote) || "0:0:0:0:0:0:0:1".equals(remote);
    String proto = loopback ? header(request, "X-Forwarded-Proto") : "";
    String host = loopback ? header(request, "X-Forwarded-Host") : "";
    if (!proto.equals("https") && !proto.equals("http")) proto = request.getScheme();
    if (!host.matches("[A-Za-z0-9.:-]{1,200}")) host = request.getHeader("Host");
    if (host == null || host.isBlank()) host = "127.0.0.1";
    return proto + "://" + host;
  }

  private static String header(HttpServletRequest request, String name) {
    String value = request.getHeader(name);
    return value == null ? "" : value.trim().toLowerCase();
  }
}
