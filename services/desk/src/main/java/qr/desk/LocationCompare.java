package qr.desk;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** QR-61: compare only the locations this sign-in can open. Mixed currencies stay separate. */
@Service
public class LocationCompare {
  private final AccessPolicy access;
  private final CatalogClient catalog;
  private final AnalyticsClient analytics;
  private final SubscriptionService subscriptions;
  private final MembershipRepository memberships;

  public LocationCompare(
      AccessPolicy access,
      CatalogClient catalog,
      AnalyticsClient analytics,
      SubscriptionService subscriptions,
      MembershipRepository memberships) {
    this.access = access;
    this.catalog = catalog;
    this.analytics = analytics;
    this.subscriptions = subscriptions;
    this.memberships = memberships;
  }

  public Map<String, Object> report(Account account, String requested) {
    List<String> entitled = entitled(account);
    if (requested != null && !requested.isBlank() && !entitled.contains(requested) && !(account != null && account.operator())) {
      throw new BusinessService.ManageException("This sign-in cannot compare that location.");
    }
    List<String> slugs = entitled;
    if (account != null && account.operator() && requested != null && !requested.isBlank()) {
      slugs = List.of(requested);
    }
    List<Map<String, Object>> locations = new ArrayList<>();
    Map<String, Long> revenue = new LinkedHashMap<>();
    for (String slug : slugs) {
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("slug", slug);
      try {
        Company company = catalog.findBySlug(slug).orElse(null);
        if (company != null) row.put("name", company.name());
        else row.put("name", memberships.locationName(slug));
      } catch (RuntimeException ignored) {
        row.put("name", memberships.locationName(slug));
      }
      Map<String, Object> placement = Map.of();
      try {
        placement = analytics.placementCompare(slug, 28, "", "", "", "");
      } catch (RuntimeException ignored) {
        placement = Map.of();
      }
      row.put("opens", number(placement.get("opens")));
      row.put("actions", number(placement.get("actions")));
      locations.add(row);
    }
    java.util.Set<String> seen = new java.util.LinkedHashSet<>();
    for (String slug : slugs) {
      for (SubscriptionService.Invoice invoice : subscriptions.invoices(slug)) {
        if (!"paid".equals(invoice.status()) || !seen.add(invoice.id())) continue;
        revenue.merge(invoice.currency(), invoice.total(), Long::sum);
      }
    }
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("locations", locations);
    out.put("revenueByCurrency", revenue);
    return out;
  }

  public List<String> entitled(Account account) {
    if (account == null) return List.of();
    if (account.operator()) return List.of();
    return access.slugs(account);
  }

  private static long number(Object value) {
    return value instanceof Number number ? number.longValue() : 0L;
  }
}
