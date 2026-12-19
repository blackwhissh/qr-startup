package qr.analytics;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CompanyRepository {
  private final JdbcTemplate jdbc;

  public CompanyRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<Company> list() {
    return jdbc.query(
        """
        select id, slug, name, category, timezone, locale,
               google_account_id, google_location_id, google_average_rating,
               google_total_review_count, last_review_sync_at, google_connected
        from companies
        order by name
        """,
        (rs, row) -> map(rs));
  }

  public Optional<Company> findBySlug(String slug) {
    List<Company> rows =
        jdbc.query(
            """
            select id, slug, name, category, timezone, locale,
                   google_account_id, google_location_id, google_average_rating,
                   google_total_review_count, last_review_sync_at, google_connected
            from companies
            where slug = ?
            """,
            (rs, row) -> map(rs),
            slug);
    return rows.stream().findFirst();
  }

  public Optional<Company> findById(long id) {
    List<Company> rows =
        jdbc.query(
            """
            select id, slug, name, category, timezone, locale,
                   google_account_id, google_location_id, google_average_rating,
                   google_total_review_count, last_review_sync_at, google_connected
            from companies
            where id = ?
            """,
            (rs, row) -> map(rs),
            id);
    return rows.stream().findFirst();
  }

  public void upsertSeed(
      String slug,
      String name,
      String category,
      String timezone,
      String locale,
      boolean googleConnected) {
    Integer count =
        jdbc.queryForObject("select count(*) from companies where slug = ?", Integer.class, slug);
    if (count != null && count > 0) return;
    jdbc.update(
        """
        insert into companies (slug, name, category, timezone, locale, google_connected)
        values (?, ?, ?, ?, ?, ?)
        """,
        slug,
        name,
        category,
        timezone,
        locale,
        googleConnected);
  }

  public long insert(String slug, String name, String category, String timezone, String locale) {
    jdbc.update(
        """
        insert into companies (slug, name, category, timezone, locale, google_connected)
        values (?, ?, ?, ?, ?, false)
        """,
        slug,
        name,
        category,
        timezone,
        locale);
    return findBySlug(slug).orElseThrow().id();
  }

  public void rename(long id, String name) {
    jdbc.update("update companies set name = ? where id = ?", name, id);
  }

  public void deleteBySlug(String slug) {
    findBySlug(slug)
        .ifPresent(
            company -> {
              jdbc.update("delete from events where company_id = ?", company.id());
              jdbc.update("delete from reviews where company_id = ?", company.id());
              jdbc.update("delete from companies where id = ?", company.id());
            });
  }

  public void markGoogleDisconnected(long companyId) {
    jdbc.update("update companies set google_connected = false where id = ?", companyId);
  }

  public void markGoogleConnected(long companyId, String accountId, String locationId) {
    jdbc.update(
        """
        update companies
        set google_connected = true,
            google_account_id = ?,
            google_location_id = ?
        where id = ?
        """,
        accountId,
        locationId,
        companyId);
  }

  public void recordSync(long companyId, double averageRating, int totalCount, long syncedAt) {
    jdbc.update(
        """
        update companies
        set google_average_rating = ?,
            google_total_review_count = ?,
            last_review_sync_at = ?,
            google_connected = true
        where id = ?
        """,
        averageRating,
        totalCount,
        syncedAt,
        companyId);
  }

  private static Company map(ResultSet rs) throws SQLException {
    return new Company(
        rs.getLong("id"),
        rs.getString("slug"),
        rs.getString("name"),
        rs.getString("category"),
        rs.getString("timezone"),
        rs.getString("locale"),
        rs.getString("google_account_id"),
        rs.getString("google_location_id"),
        (Double) rs.getObject("google_average_rating"),
        (Integer) rs.getObject("google_total_review_count"),
        (Long) rs.getObject("last_review_sync_at"),
        rs.getBoolean("google_connected"));
  }
}