package qr.desk;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class MembershipRepository {
  private final JdbcTemplate jdbc;

  public MembershipRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<String> slugs(long accountId) {
    return jdbc.query(
        """
        select l.slug
        from memberships m
        join locations l on l.id = m.location_id
        where m.account_id = ?
        order by l.slug
        """,
        (rs, row) -> rs.getString(1),
        accountId);
  }

  public Optional<String> role(long accountId, String slug) {
    List<String> roles =
        jdbc.query(
            """
            select m.role
            from memberships m
            join locations l on l.id = m.location_id
            where m.account_id = ? and l.slug = ?
            """,
            (rs, row) -> rs.getString(1),
            accountId,
            slug);
    return roles.stream().findFirst();
  }

  public void attachOwner(long accountId, String slug, String name) {
    String label = name == null || name.isBlank() ? slug : name;
    Long organizationId = id("select id from organizations where slug = ?", slug);
    if (organizationId == null) {
      jdbc.update("insert into organizations (slug, name) values (?, ?)", slug, label);
      organizationId = id("select id from organizations where slug = ?", slug);
    }
    Long locationId = id("select id from locations where slug = ?", slug);
    if (locationId == null) {
      jdbc.update(
          "insert into locations (organization_id, slug, name) values (?, ?, ?)",
          organizationId,
          slug,
          label);
      locationId = id("select id from locations where slug = ?", slug);
    }
    Integer existing =
        jdbc.queryForObject(
            "select count(*) from memberships where account_id = ? and location_id = ?",
            Integer.class,
            accountId,
            locationId);
    if (existing != null && existing > 0) return;
    jdbc.update(
        """
        insert into memberships (account_id, organization_id, location_id, role)
        values (?, ?, ?, 'owner')
        """,
        accountId,
        organizationId,
        locationId);
  }

  private Long id(String sql, String slug) {
    List<Long> rows = jdbc.query(sql, (rs, row) -> rs.getLong(1), slug);
    return rows.stream().findFirst().orElse(null);
  }
}
