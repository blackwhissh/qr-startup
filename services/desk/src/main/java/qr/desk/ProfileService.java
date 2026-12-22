package qr.desk;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ProfileService {
  private static final java.util.regex.Pattern TIME =
      java.util.regex.Pattern.compile("(?:[01]\\d|2[0-6]):[0-5]\\d");

  private final CatalogClient catalog;
  private final AnalyticsClient analytics;

  public ProfileService(CatalogClient catalog, AnalyticsClient analytics) {
    this.catalog = catalog;
    this.analytics = analytics;
  }

  public BrandProfile load(String slug) {
    return catalog.profile(slug);
  }

  public BrandProfile publishedProfile(String slug) {
    return catalog.publishedProfile(slug);
  }

  public String save(Company company, BrandProfile profile) {
    return save(company, profile, "system");
  }

  public String save(Company company, BrandProfile profile, String editor) {
    String warning = catalog.saveProfile(company.slug(), profile, editor);
    analytics.rename(company.slug(), profile.name());
    return warning == null ? "" : warning;
  }

  public String saveDraft(Company company, BrandProfile profile, String editor) {
    String warning = catalog.saveDraft(company.slug(), profile, editor);
    return warning == null ? "" : warning;
  }

  public boolean hasDraft(String slug) {
    return catalog.hasDraft(slug);
  }

  public BrandProfile withPrices(BrandProfile current, jakarta.servlet.http.HttpServletRequest request) {
    java.util.List<BrandProfile.MenuGroup> groups = new java.util.ArrayList<>();
    int index = 0;
    for (BrandProfile.MenuGroup group : current.groups() == null ? java.util.List.<BrandProfile.MenuGroup>of() : current.groups()) {
      String[] prices = request.getParameterValues("itemPrice" + index);
      java.util.List<BrandProfile.Dish> items = new java.util.ArrayList<>();
      int itemIndex = 0;
      for (BrandProfile.Dish item : group.items() == null ? java.util.List.<BrandProfile.Dish>of() : group.items()) {
        String raw = prices == null || itemIndex >= prices.length ? item.price() : prices[itemIndex];
        String price = checkedPrice(raw);
        items.add(new BrandProfile.Dish(item.id(), item.name(), item.detail(), price));
        itemIndex += 1;
      }
      groups.add(new BrandProfile.MenuGroup(group.id(), group.title(), group.note(), items));
      index += 1;
    }
    return new BrandProfile(
        current.name(),
        current.description(),
        current.about(),
        current.street(),
        current.postalCode(),
        current.city(),
        current.place(),
        current.phone(),
        current.hours(),
        current.menus(),
        groups,
        current.facts(),
        current.links(),
        current.revision());
  }

  static String checkedPrice(String raw) {
    String price = raw == null ? "" : raw.trim().replace('\u00a0', ' ');
    if (price.isEmpty()) return "";
    if (price.length() > 24 || !price.matches("\\d{1,4}([.,]\\d{1,2})?(\\s?€)?")) {
      throw new BusinessService.ManageException("Enter a price such as 2,60 €.");
    }
    return price;
  }

  public java.util.List<CatalogClient.RevisionSummary> history(String slug) {
    return catalog.revisions(slug);
  }

  public String revert(Company company, long targetRevision, Long expectedRevision, String editor) {
    String warning = catalog.revertProfile(company.slug(), targetRevision, expectedRevision, editor);
    return warning == null ? "" : warning;
  }

  public BrandProfile draft(HttpServletRequest request) {
    return read(request, false);
  }

  public BrandProfile clean(HttpServletRequest request) {
    return read(request, true);
  }

  private BrandProfile read(HttpServletRequest request, boolean strict) {
    String name = text(request, "name", 2, 80, strict, "Enter the business name.");
    String description = text(request, "description", 10, 400, strict, "Describe the business in one or two sentences.");
    String about = text(request, "about", 10, 800, strict, "Enter the text guests should read.");
    String street = text(request, "street", 2, 120, strict, "Enter the street address.");
    String city = text(request, "city", 2, 60, strict, "Enter the city.");
    String place = optional(request, "place", 2, 60, strict, "The card location is too long.");
    String postal = optional(request, "postalCode", 4, 10, strict, "Enter a postal code.");
    if (strict && !postal.isEmpty() && !postal.matches("[0-9A-Za-z][0-9A-Za-z -]{2,9}")) {
      throw new BusinessService.ManageException("Enter a postal code.");
    }
    String phone = strict ? BusinessService.phone(request.getParameter("phone")) : clip(request.getParameter("phone"), 24);
    List<BrandProfile.Hour> hours = hours(request, strict);
    List<BrandProfile.MenuLink> menus = menus(request, strict);
    List<BrandProfile.MenuGroup> groups = groups(request, strict);
    List<String> facts = facts(request, strict);
    List<BrandProfile.Link> links = links(request, strict);
    String booking = clip(request.getParameter("booking"), 400);
    if (!booking.isBlank()) {
      if (strict) booking = https(booking, "The booking link has to start with https://.");
      List<BrandProfile.Link> merged = new ArrayList<>();
      merged.add(new BrandProfile.Link("Booking", booking));
      for (BrandProfile.Link link : links) {
        if (!"Booking".equals(link.label())) merged.add(link);
      }
      if (strict && merged.size() > 8) throw new BusinessService.ManageException("Too many links.");
      links = List.copyOf(merged);
    }
    Long revision = revision(request);
    return new BrandProfile(
        name, description, about, street, postal, city, place, phone, hours, menus, groups, facts, links, revision);
  }

  private static Long revision(HttpServletRequest request) {
    String raw = request.getParameter("revision");
    if (raw == null || raw.isBlank()) return null;
    try {
      return Long.parseLong(raw.trim());
    } catch (NumberFormatException error) {
      return null;
    }
  }

  private List<BrandProfile.Hour> hours(HttpServletRequest request, boolean strict) {
    String[] labels = values(request, "hourLabel");
    String[] opens = values(request, "hourOpen");
    String[] closes = values(request, "hourClose");
    int count = Math.max(labels.length, Math.max(opens.length, closes.length));
    if (strict && count > 14) throw new BusinessService.ManageException("Too many opening hours.");
    count = Math.min(count, 14);
    List<BrandProfile.Hour> rows = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      String label = clip(at(labels, i), 40);
      String open = clip(at(opens, i), 5);
      String close = clip(at(closes, i), 5);
      List<Integer> days = days(request, i, strict);
      if (label.isBlank() && open.isBlank() && close.isBlank() && days.isEmpty()) continue;
      if (!strict) {
        rows.add(new BrandProfile.Hour(label, days, open, close));
        continue;
      }
      label = BusinessService.line(label, 1, 40, "Each opening-hours row needs a label.");
      if (days.isEmpty()) throw new BusinessService.ManageException("Choose at least one day for " + label + ".");
      if (!TIME.matcher(open).matches() || !TIME.matcher(close).matches() || close.compareTo(open) <= 0) {
        throw new BusinessService.ManageException(
            "Enter an opening and a later closing time. Use 26:00 for 02:00 the next morning.");
      }
      rows.add(new BrandProfile.Hour(label, days, open, close));
    }
    return List.copyOf(rows);
  }

  private static List<Integer> days(HttpServletRequest request, int index, boolean strict) {
    String[] found = request.getParameterValues("days" + index);
    if (found == null) return List.of();
    List<Integer> days = new ArrayList<>();
    for (String value : found) {
      if (value == null || !value.matches("[0-6]")) {
        if (strict) throw new BusinessService.ManageException("Choose a valid day.");
        continue;
      }
      int day = Integer.parseInt(value);
      if (!days.contains(day)) days.add(day);
    }
    days.sort(Integer::compareTo);
    return List.copyOf(days);
  }

  private List<BrandProfile.MenuLink> menus(HttpServletRequest request, boolean strict) {
    String[] titles = values(request, "menuTitle");
    String[] details = values(request, "menuDetail");
    String[] hrefs = values(request, "menuHref");
    int count = Math.max(titles.length, Math.max(details.length, hrefs.length));
    if (strict && count > 8) throw new BusinessService.ManageException("Too many menu links.");
    count = Math.min(count, 8);
    List<BrandProfile.MenuLink> rows = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      String title = clip(at(titles, i), 80);
      String detail = clip(at(details, i), 120);
      String href = clip(at(hrefs, i), 400);
      if (title.isBlank() && detail.isBlank() && href.isBlank()) continue;
      if (!strict) {
        rows.add(new BrandProfile.MenuLink(title, detail, href));
        continue;
      }
      title = BusinessService.line(title, 1, 80, "Each menu link needs a title.");
      detail = detail.isBlank() ? "" : BusinessService.line(detail, 1, 120, "The menu link detail is too long.");
      href = href.isBlank() ? "" : https(href, "Menu links have to start with https://.");
      rows.add(new BrandProfile.MenuLink(title, detail, href));
    }
    return List.copyOf(rows);
  }

  private List<BrandProfile.MenuGroup> groups(HttpServletRequest request, boolean strict) {
    String[] titles = values(request, "groupTitle");
    String[] notes = values(request, "groupNote");
    String[] ids = values(request, "groupId");
    int count = Math.max(titles.length, notes.length);
    if (strict && count > 8) throw new BusinessService.ManageException("Too many menu groups.");
    count = Math.min(count, 8);
    List<BrandProfile.MenuGroup> groups = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      String title = clip(at(titles, i), 60);
      String note = clip(at(notes, i), 80);
      String id = clip(at(ids, i), 40);
      List<BrandProfile.Dish> items = dishes(request, i, strict);
      if (title.isBlank() && note.isBlank() && items.isEmpty()) continue;
      if (!strict) {
        groups.add(new BrandProfile.MenuGroup(id, title, note, items));
        continue;
      }
      title = BusinessService.line(title, 1, 60, "Each menu group needs a title.");
      note = note.isBlank() ? "" : BusinessService.line(note, 1, 80, "The menu note is too long.");
      if (items.isEmpty()) throw new BusinessService.ManageException("Add a dish to " + title + ", or remove the group.");
      groups.add(new BrandProfile.MenuGroup(id, title, note, items));
    }
    return List.copyOf(groups);
  }

  private List<BrandProfile.Dish> dishes(HttpServletRequest request, int group, boolean strict) {
    String[] names = values(request, "itemName" + group);
    String[] details = values(request, "itemDetail" + group);
    String[] prices = values(request, "itemPrice" + group);
    String[] ids = values(request, "itemId" + group);
    int count = Math.max(names.length, Math.max(details.length, prices.length));
    if (strict && count > 40) throw new BusinessService.ManageException("Too many dishes in one group.");
    count = Math.min(count, 40);
    List<BrandProfile.Dish> items = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      String name = clip(at(names, i), 80);
      String detail = clip(at(details, i), 120);
      String id = clip(at(ids, i), 40);
      // Validate prices before clipping so overlong input is rejected instead of silently truncated.
      String priceInput = normalize(at(prices, i));
      String price = strict ? priceInput : clip(at(prices, i), 24);
      if (name.isBlank() && detail.isBlank() && priceInput.isBlank()) continue;
      if (!strict) {
        items.add(new BrandProfile.Dish(id, name, detail, price));
        continue;
      }
      name = BusinessService.line(name, 1, 80, "Each dish needs a name.");
      detail = detail.isBlank() ? "" : BusinessService.line(detail, 1, 120, "A dish detail is too long.");
      price = priceInput.isBlank() ? "" : checkedPrice(priceInput);
      items.add(new BrandProfile.Dish(id, name, detail, price));
    }
    return List.copyOf(items);
  }

  private List<String> facts(HttpServletRequest request, boolean strict) {
    String raw = request.getParameter("facts");
    if (raw == null || raw.isBlank()) return List.of();
    String[] lines = raw.replace("\r\n", "\n").replace('\r', '\n').split("\n");
    List<String> facts = new ArrayList<>();
    for (String line : lines) {
      String fact = clip(line, 40);
      if (fact.isBlank()) continue;
      if (facts.size() >= 12) {
        if (strict) throw new BusinessService.ManageException("Too many details.");
        break;
      }
      facts.add(strict ? BusinessService.line(fact, 1, 40, "Each detail has to be 40 characters or less.") : fact);
    }
    return List.copyOf(facts);
  }

  private List<BrandProfile.Link> links(HttpServletRequest request, boolean strict) {
    String[] labels = values(request, "linkLabel");
    String[] hrefs = values(request, "linkHref");
    int count = Math.max(labels.length, hrefs.length);
    if (strict && count > 8) throw new BusinessService.ManageException("Too many links.");
    count = Math.min(count, 8);
    List<BrandProfile.Link> links = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      String label = clip(at(labels, i), 40);
      String href = clip(at(hrefs, i), 400);
      if (label.isBlank() && href.isBlank()) continue;
      if (!strict) {
        links.add(new BrandProfile.Link(label, href));
        continue;
      }
      label = BusinessService.line(label, 1, 40, "Each link needs a name and an https address.");
      href = https(href, "Each link needs a name and an https address.");
      links.add(new BrandProfile.Link(label, href));
    }
    return List.copyOf(links);
  }

  private static String text(HttpServletRequest request, String name, int min, int max, boolean strict, String message) {
    String value = request.getParameter(name);
    if (!strict) return clip(value, max);
    return BusinessService.line(value, min, max, message);
  }

  private static String optional(HttpServletRequest request, String name, int min, int max, boolean strict, String message) {
    String value = clip(request.getParameter(name), max);
    if (value.isEmpty()) return "";
    if (!strict) return value;
    return BusinessService.line(value, min, max, message);
  }

  private static String https(String value, String message) {
    String text = value == null ? "" : value.trim();
    if (text.length() > 400 || text.chars().anyMatch(ch -> ch <= 32 || ch == '<' || ch == '>' || ch == '"' || ch == '\\')) {
      throw new BusinessService.ManageException(message);
    }
    try {
      URI uri = URI.create(text);
      if (!"https".equalsIgnoreCase(uri.getScheme())
          || uri.getHost() == null
          || uri.getHost().isBlank()
          || uri.getUserInfo() != null) {
        throw new BusinessService.ManageException(message);
      }
    } catch (IllegalArgumentException error) {
      throw new BusinessService.ManageException(message);
    }
    return text;
  }

  private static String[] values(HttpServletRequest request, String name) {
    String[] found = request.getParameterValues(name);
    return found == null ? new String[0] : found;
  }

  private static String at(String[] values, int index) {
    return index < values.length && values[index] != null ? values[index] : "";
  }

  private static String normalize(String value) {
    return value == null ? "" : value.replaceAll("\\s+", " ").trim();
  }

  private static String clip(String value, int max) {
    String text = normalize(value);
    return text.length() > max ? text.substring(0, max) : text;
  }
}
