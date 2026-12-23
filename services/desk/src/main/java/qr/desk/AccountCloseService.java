package qr.desk;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** QR-59: scoped export, ownership transfer, and delayed account closure. */
@Service
public class AccountCloseService {
  static final long RETENTION_MS = 90L * 24 * 60 * 60 * 1000;

  private final JdbcTemplate jdbc;
  private final MembershipRepository memberships;
  private final AccountRepository accounts;
  private final AccessPolicy access;

  public AccountCloseService(
      JdbcTemplate jdbc, MembershipRepository memberships, AccountRepository accounts, AccessPolicy access) {
    this.jdbc = jdbc;
    this.memberships = memberships;
    this.accounts = accounts;
    this.access = access;
  }

  public Map<String, Object> export(Account actor, String slug) {
    requireExport(actor, slug);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("slug", slug);
    List<Map<String, String>> members = new ArrayList<>();
    for (MembershipRepository.Member member : memberships.members(slug)) {
      members.add(Map.of("email", member.email(), "role", member.role()));
    }
    out.put("members", members);
    out.put(
        "invoices",
        jdbc.query(
            """
            select i.id, i.status, i.total, i.currency
            from invoices i
            join organizations o on o.id = i.organization_id
            where o.slug = ?
            order by i.issued_at
            """,
            (rs, row) ->
                Map.of(
                    "id", rs.getString("id"),
                    "status", rs.getString("status"),
                    "totalMinor", rs.getLong("total"),
                    "currency", rs.getString("currency")),
            slug));
    out.put("hold", holdReason(slug));
    out.put("closure", closure(slug));
    out.put("retentionDays", 90);
    return out;
  }

  public void transfer(Account actor, String slug, String email) {
    requireOwner(actor, slug);
    String normalized = email == null ? "" : email.trim().toLowerCase();
    Account recipient = accounts.findByEmail(normalized).orElse(null);
    if (recipient == null || !accounts.verified(recipient.id()) || memberships.role(recipient.id(), slug).isEmpty()) {
      throw new BusinessService.ManageException("Transfer needs a verified member of this location.");
    }
    if (recipient.id() == actor.id()) {
      throw new BusinessService.ManageException("Choose another member.");
    }
    memberships.setRole(recipient.id(), slug, "owner");
    memberships.setRole(actor.id(), slug, "admin");
  }

  public Map<String, Object> close(Account actor, String slug) {
    Map<String, Object> existing = closure(slug);
    if (existing != null) {
      requireExport(actor, slug);
      if ("closed".equals(existing.get("status"))
          && Instant.now().toEpochMilli() >= ((Number) existing.get("purgeAfter")).longValue()
          && holdReason(slug) == null) {
        purge(slug);
        return closure(slug);
      }
      return existing;
    }
    requireOwner(actor, slug);
    if (holdReason(slug) != null) {
      throw new BusinessService.ManageException("A legal hold blocks deletion.");
    }
    if (memberships.ownerCount(slug) <= 1) {
      throw new BusinessService.ManageException("The last owner cannot close this account.");
    }
    long now = Instant.now().toEpochMilli();
    jdbc.update(
        """
        insert into account_closures (slug, requested_by, requested_at, purge_after, status)
        values (?, ?, ?, ?, 'closed')
        """,
        slug,
        actor.email(),
        now,
        now + RETENTION_MS);
    accounts.markClosed(actor.id());
    accounts.bumpSession(actor.id());
    memberships.remove(actor.id(), slug);
    return closure(slug);
  }

  public void hold(Account actor, String slug, String reason) {
    if (actor == null || !actor.operator()) {
      throw new BusinessService.ManageException("Only the operator can set a legal hold.");
    }
    jdbc.update("delete from organization_holds where slug = ?", slug);
    jdbc.update(
        "insert into organization_holds (slug, reason, created_at) values (?, ?, ?)",
        slug,
        reason == null || reason.isBlank() ? "legal hold" : reason.trim(),
        Instant.now().toEpochMilli());
  }

  public void clearHold(Account actor, String slug) {
    if (actor == null || !actor.operator()) {
      throw new BusinessService.ManageException("Only the operator can clear a legal hold.");
    }
    jdbc.update("delete from organization_holds where slug = ?", slug);
  }

  public String holdReason(String slug) {
    List<String> rows = jdbc.query("select reason from organization_holds where slug = ?", (rs, row) -> rs.getString(1), slug);
    return rows.stream().findFirst().orElse(null);
  }

  public Map<String, Object> closure(String slug) {
    List<Map<String, Object>> rows =
        jdbc.query(
            "select status, purge_after, requested_at from account_closures where slug = ?",
            (rs, row) -> {
              Map<String, Object> map = new LinkedHashMap<>();
              map.put("status", rs.getString("status"));
              map.put("purgeAfter", rs.getLong("purge_after"));
              map.put("requestedAt", rs.getLong("requested_at"));
              return map;
            },
            slug);
    return rows.stream().findFirst().orElse(null);
  }

  private void purge(String slug) {
    jdbc.update("update account_closures set status = 'purged' where slug = ?", slug);
  }

  private void requireExport(Account actor, String slug) {
    if (actor == null || !access.allows(actor, slug, AccessPolicy.Capability.EXPORT)) {
      throw new BusinessService.ManageException("This sign-in cannot export that account.");
    }
  }

  private void requireOwner(Account actor, String slug) {
    if (actor == null || (!actor.operator() && !"owner".equals(memberships.role(actor.id(), slug).orElse("")))) {
      throw new BusinessService.ManageException("Only an owner can change account closure.");
    }
  }
}
