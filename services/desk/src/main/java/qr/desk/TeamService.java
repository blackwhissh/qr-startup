package qr.desk;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** QR-33: single-use invitations, immediate removal, and an audit trail. */
@Service
public class TeamService {
  static final long INVITE_TTL_MS = 48 * 60 * 60_000L;
  private static final Set<String> INVITE_ROLES = Set.of("admin", "manager", "staff");

  private final JdbcTemplate jdbc;
  private final MembershipRepository memberships;
  private final AccountRepository accounts;
  private final ManageAuth auth;
  private final SecureRandom random = new SecureRandom();

  public TeamService(
      JdbcTemplate jdbc,
      MembershipRepository memberships,
      AccountRepository accounts,
      ManageAuth auth) {
    this.jdbc = jdbc;
    this.memberships = memberships;
    this.accounts = accounts;
    this.auth = auth;
  }

  public List<MembershipRepository.Member> members(Account actor, String slug) {
    requireManager(actor, slug);
    return memberships.members(slug);
  }

  public String invite(Account actor, String slug, String email, String role) {
    requireManager(actor, slug);
    String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    String chosen = role == null ? "" : role.trim().toLowerCase(Locale.ROOT);
    if (!normalized.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+") || normalized.length() > 200) {
      throw new BusinessService.ManageException("Enter an email address.");
    }
    if (!INVITE_ROLES.contains(chosen)) {
      throw new BusinessService.ManageException("Choose admin, manager, or staff.");
    }
    if ("admin".equals(chosen) && !"owner".equals(roleOf(actor, slug)) && !actor.operator()) {
      throw new BusinessService.ManageException("Only an owner can invite an admin.");
    }
    byte[] bytes = new byte[24];
    random.nextBytes(bytes);
    String token = HexFormat.of().formatHex(bytes);
    long now = System.currentTimeMillis();
    jdbc.update(
        """
        insert into invitations (token_hash, email, location_slug, role, expires_at, used_at, created_by, created_at)
        values (?, ?, ?, ?, ?, null, ?, ?)
        """,
        hash(token),
        normalized,
        slug,
        chosen,
        now + INVITE_TTL_MS,
        actor.id(),
        now);
    audit(actor.email(), "invite", slug, normalized + " " + chosen);
    return token;
  }

  public void accept(String token, String password) {
    Invite invite = openInvite(token);
    if (password == null || password.length() < 10) {
      throw new BusinessService.ManageException("Use a password of at least 10 characters.");
    }
    if (accounts.findByEmail(invite.email()).isPresent()) {
      throw new BusinessService.ManageException("That email already has a sign-in.");
    }
    String name =
        jdbc.query(
                "select name from locations where slug = ?",
                (rs, row) -> rs.getString(1),
                invite.locationSlug())
            .stream()
            .findFirst()
            .orElse(invite.locationSlug());
    accounts.insertMember(invite.email(), auth.hash(password), invite.locationSlug(), name);
    Account created = accounts.findByEmail(invite.email()).orElseThrow();
    memberships.add(created.id(), invite.locationSlug(), invite.role());
    jdbc.update("update invitations set used_at = ? where id = ?", System.currentTimeMillis(), invite.id());
    audit(invite.email(), "invite-accepted", invite.locationSlug(), invite.role());
  }

  public void remove(Account actor, String slug, long accountId) {
    requireManager(actor, slug);
    String role = memberships.role(accountId, slug).orElse("");
    if (role.isEmpty()) throw new BusinessService.ManageException("That person is not on this team.");
    if ("owner".equals(role) && memberships.ownerCount(slug) <= 1) {
      audit(actor.email(), "remove-rejected", slug, "last owner");
      throw new BusinessService.ManageException("The last owner cannot be removed.");
    }
    if (!actor.operator() && "owner".equals(role) && !"owner".equals(roleOf(actor, slug))) {
      throw new BusinessService.ManageException("Only an owner can remove an owner.");
    }
    memberships.remove(accountId, slug);
    accounts.bumpSession(accountId);
    String email = accounts.findById(accountId).map(Account::email).orElse("account");
    audit(actor.email(), "remove", slug, email);
  }

  public Invite peek(String token) {
    return openInvite(token);
  }

  private Invite openInvite(String token) {
    if (token == null || !token.matches("[0-9a-f]{48}")) {
      throw new BusinessService.ManageException("This invitation is not valid.");
    }
    List<Invite> rows =
        jdbc.query(
            """
            select id, email, location_slug, role, expires_at, used_at
            from invitations where token_hash = ?
            """,
            (rs, row) ->
                new Invite(
                    rs.getLong("id"),
                    rs.getString("email"),
                    rs.getString("location_slug"),
                    rs.getString("role"),
                    rs.getLong("expires_at"),
                    rs.getObject("used_at") == null ? null : rs.getLong("used_at")),
            hash(token));
    if (rows.isEmpty()) throw new BusinessService.ManageException("This invitation is not valid.");
    Invite invite = rows.get(0);
    if (invite.usedAt() != null || invite.expiresAt() < System.currentTimeMillis()) {
      throw new BusinessService.ManageException("This invitation is not valid.");
    }
    return invite;
  }

  private void requireManager(Account actor, String slug) {
    if (actor == null) throw new BusinessService.ManageException("Sign in required.");
    if (actor.operator()) return;
    String role = roleOf(actor, slug);
    if (!"owner".equals(role) && !"admin".equals(role)) {
      throw new BusinessService.ManageException("This sign-in cannot manage the team.");
    }
  }

  private String roleOf(Account actor, String slug) {
    if (actor.operator()) return "operator";
    String assigned = memberships.role(actor.id(), slug).orElse("");
    if (!assigned.isEmpty()) return assigned;
    if ("owner".equals(actor.role()) && slug.equals(actor.companySlug())) return "owner";
    return "";
  }

  private void audit(String actor, String action, String slug, String detail) {
    jdbc.update(
        """
        insert into audit_events (at, actor_email, action, location_slug, detail)
        values (?, ?, ?, ?, ?)
        """,
        System.currentTimeMillis(),
        actor,
        action,
        slug,
        detail.length() > 240 ? detail.substring(0, 240) : detail);
  }

  static String hash(String token) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (Exception error) {
      throw new IllegalStateException(error);
    }
  }

  public record Invite(long id, String email, String locationSlug, String role, long expiresAt, Long usedAt) {}
}
