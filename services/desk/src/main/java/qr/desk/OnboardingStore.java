package qr.desk;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class OnboardingStore {
  private final JdbcTemplate jdbc;

  public OnboardingStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void start(long accountId, String requestKey) {
    jdbc.update(
        """
        insert into onboarding_progress (account_id, step, request_key, updated_at)
        values (?, 'type', ?, ?)
        """,
        accountId,
        requestKey,
        Instant.now().toEpochMilli());
  }

  public Optional<Progress> find(long accountId) {
    List<Progress> rows =
        jdbc.query(
            """
            select account_id, step, business_type, business_name, city, street, phone, description,
                   menu_note, hours_note, request_key, organization_slug
            from onboarding_progress where account_id = ?
            """,
            (rs, row) ->
                new Progress(
                    rs.getLong("account_id"),
                    rs.getString("step"),
                    rs.getString("business_type"),
                    rs.getString("business_name"),
                    rs.getString("city"),
                    rs.getString("street"),
                    rs.getString("phone"),
                    rs.getString("description"),
                    rs.getString("menu_note"),
                    rs.getString("hours_note"),
                    rs.getString("request_key"),
                    rs.getString("organization_slug")),
            accountId);
    return rows.stream().findFirst();
  }

  public void save(Progress progress) {
    jdbc.update(
        """
        update onboarding_progress
        set step = ?, business_type = ?, business_name = ?, city = ?, street = ?, phone = ?,
            description = ?, menu_note = ?, hours_note = ?, organization_slug = ?, updated_at = ?
        where account_id = ?
        """,
        progress.step(),
        progress.businessType(),
        progress.businessName(),
        progress.city(),
        progress.street(),
        progress.phone(),
        progress.description(),
        progress.menuNote(),
        progress.hoursNote(),
        progress.organizationSlug(),
        Instant.now().toEpochMilli(),
        progress.accountId());
  }

  public record Progress(
      long accountId,
      String step,
      String businessType,
      String businessName,
      String city,
      String street,
      String phone,
      String description,
      String menuNote,
      String hoursNote,
      String requestKey,
      String organizationSlug) {}
}
