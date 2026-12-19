package qr.desk;

import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class EntitlementService {
  private final JdbcTemplate jdbc;
  private final PlanCatalog plans;

  public EntitlementService(JdbcTemplate jdbc, PlanCatalog plans) {
    this.jdbc = jdbc;
    this.plans = plans;
  }

  public void startTrialIfMissing(String locationSlug) {
    Long organizationId = organizationId(locationSlug);
    if (organizationId == null || planRow(organizationId) != null) return;
    long ends = Instant.now().toEpochMilli() + plans.trialDays() * 24L * 60L * 60L * 1000L;
    jdbc.update(
        """
        insert into organization_plans (organization_id, plan, trial_ends_at, updated_at)
        values (?, 'trial', ?, ?)
        """,
        organizationId,
        ends,
        Instant.now().toEpochMilli());
  }

  public void keepPilotIfMissing(long organizationId) {
    if (planRow(organizationId) != null) return;
    jdbc.update(
        """
        insert into organization_plans (organization_id, plan, trial_ends_at, updated_at)
        values (?, 'pilot', null, ?)
        """,
        organizationId,
        Instant.now().toEpochMilli());
  }

  public boolean expired(String locationSlug) {
    Plan plan = planFor(locationSlug);
    if (plan == null) return false;
    long now = Instant.now().toEpochMilli();
    if ("past_due".equals(plan.status()) || "cancelled".equals(plan.status())) {
      return plan.graceUntil() == null || plan.graceUntil() <= now;
    }
    if ("active".equals(plan.status()) && !"trial".equals(plan.name())) return false;
    return "trial".equals(plan.name()) && plan.trialEndsAt() != null && plan.trialEndsAt() <= now;
  }

  public Plan planFor(String locationSlug) {
    Long organizationId = organizationId(locationSlug);
    return organizationId == null ? null : planRow(organizationId);
  }

  public int locationCount(String locationSlug) {
    Long organizationId = organizationId(locationSlug);
    if (organizationId == null) return 0;
    Integer count =
        jdbc.queryForObject(
            "select count(*) from locations where organization_id = ?", Integer.class, organizationId);
    return count == null ? 0 : count;
  }

  public void changePlan(String locationSlug, String plan) {
    String chosen = plans.normalize(plan);
    if (!plans.known(chosen)) {
      throw new BusinessService.ManageException("Choose trial, starter, pro, or pilot.");
    }
    Long organizationId = organizationId(locationSlug);
    if (organizationId == null) throw new BusinessService.ManageException("Unknown business.");
    if (locationCount(locationSlug) > plans.locationLimit(chosen)) {
      throw new BusinessService.ManageException("This plan allows fewer locations than the organization has.");
    }
    Long ends =
        "trial".equals(chosen)
            ? Instant.now().toEpochMilli() + plans.trialDays() * 24L * 60L * 60L * 1000L
            : null;
    Plan existing = planRow(organizationId);
    if (existing == null) {
      jdbc.update(
          """
          insert into organization_plans (organization_id, plan, trial_ends_at, updated_at)
          values (?, ?, ?, ?)
          """,
          organizationId,
          chosen,
          ends,
          Instant.now().toEpochMilli());
    } else {
      jdbc.update(
          """
          update organization_plans set plan = ?, trial_ends_at = ?, updated_at = ?
          where organization_id = ?
          """,
          chosen,
          ends,
          Instant.now().toEpochMilli(),
          organizationId);
    }
  }

  public void addLocation(String locationSlug, String newSlug, String name) {
    if (expired(locationSlug)) {
      throw new BusinessService.ManageException("The trial has ended.");
    }
    Plan plan = planFor(locationSlug);
    String current = plan == null ? "trial" : plan.name();
    if (locationCount(locationSlug) >= plans.locationLimit(current)) {
      throw new BusinessService.ManageException("This plan has no room for another location.");
    }
    Long organizationId = organizationId(locationSlug);
    if (organizationId == null) throw new BusinessService.ManageException("Unknown business.");
    Integer existing =
        jdbc.queryForObject("select count(*) from locations where slug = ?", Integer.class, newSlug);
    if (existing != null && existing > 0) {
      throw new BusinessService.ManageException("That location already exists.");
    }
    jdbc.update(
        "insert into locations (organization_id, slug, name) values (?, ?, ?)",
        organizationId,
        newSlug,
        name == null || name.isBlank() ? newSlug : name.trim());
    Long locationId =
        jdbc.query("select id from locations where slug = ?", (rs, row) -> rs.getLong(1), newSlug)
            .stream()
            .findFirst()
            .orElse(null);
    if (locationId == null) return;
    jdbc.update(
        """
        insert into memberships (account_id, organization_id, location_id, role)
        select m.account_id, m.organization_id, ?, m.role
        from memberships m
        join locations l on l.id = m.location_id
        where l.slug = ?
        """,
        locationId,
        locationSlug);
  }

  public void expireTrial(String locationSlug, Instant when) {
    Long organizationId = organizationId(locationSlug);
    if (organizationId == null) return;
    jdbc.update(
        "update organization_plans set plan = 'trial', trial_ends_at = ? where organization_id = ?",
        when.toEpochMilli(),
        organizationId);
  }

  private Long organizationId(String locationSlug) {
    List<Long> rows =
        jdbc.query(
            "select organization_id from locations where slug = ?",
            (rs, row) -> rs.getLong(1),
            locationSlug);
    return rows.stream().findFirst().orElse(null);
  }

  private Plan planRow(long organizationId) {
    List<Plan> rows =
        jdbc.query(
            """
            select plan, trial_ends_at, status, grace_until
            from organization_plans where organization_id = ?
            """,
            (rs, row) ->
                new Plan(
                    rs.getString("plan"),
                    rs.getObject("trial_ends_at") == null ? null : rs.getLong("trial_ends_at"),
                    rs.getString("status") == null ? "active" : rs.getString("status"),
                    rs.getObject("grace_until") == null ? null : rs.getLong("grace_until")),
            organizationId);
    return rows.stream().findFirst().orElse(null);
  }

  public record Plan(String name, Long trialEndsAt, String status, Long graceUntil) {}
}
