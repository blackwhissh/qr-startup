package qr.desk;

import java.util.List;
import org.springframework.stereotype.Component;

/**
 * QR-32 location matrix. Support (operator) stays explicit and is not a membership role.
 *
 * <p>owner and admin: view, edit, export, billing. manager: view and edit. staff: view only.
 * Review sync and demo logs stay operator-only.
 */
@Component
public class AccessPolicy {
  public enum Capability {
    VIEW,
    EDIT,
    EXPORT,
    BILLING,
    SYNC,
    AVAILABILITY,
    HANDOVER
  }

  private final MembershipRepository memberships;

  public AccessPolicy(MembershipRepository memberships) {
    this.memberships = memberships;
  }

  public boolean allows(Account account, String slug, Capability capability) {
    if (account == null || capability == null) return false;
    if (account.operator()) return true;
    if (capability == Capability.SYNC) return false;
    String role = roleOn(account, slug);
    if (role == null) return false;
    return switch (role) {
      case "owner", "admin" -> capability != Capability.SYNC;
      case "manager" ->
          capability == Capability.VIEW
              || capability == Capability.EDIT
              || capability == Capability.AVAILABILITY
              || capability == Capability.HANDOVER;
      case "staff" ->
          capability == Capability.VIEW
              || capability == Capability.AVAILABILITY
              || capability == Capability.HANDOVER;
      default -> false;
    };
  }

  public List<String> slugs(Account account) {
    if (account == null || account.operator()) return List.of();
    List<String> assigned = memberships.slugs(account.id());
    if (!assigned.isEmpty()) return assigned;
    if (legacyOwner(account)) return List.of(account.companySlug().trim());
    return List.of();
  }

  public String primarySlug(Account account) {
    List<String> assigned = slugs(account);
    return assigned.isEmpty() ? "" : assigned.get(0);
  }

  private String roleOn(Account account, String slug) {
    if (slug == null || slug.isBlank()) return null;
    String chosen = slug.trim();
    String assigned = memberships.role(account.id(), chosen).orElse(null);
    if (assigned != null) return assigned;
    if (legacyOwner(account) && chosen.equals(account.companySlug().trim())) return "owner";
    return null;
  }

  private static boolean legacyOwner(Account account) {
    return "owner".equals(account.role())
        && account.companySlug() != null
        && !account.companySlug().isBlank();
  }
}
