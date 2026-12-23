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

  public String locationName(String slug) {
    List<String> names =
        jdbc.query("select name from locations where slug = ?", (rs, row) -> rs.getString(1), slug);
    return names.isEmpty() || names.get(0) == null || names.get(0).isBlank() ? slug : names.get(0);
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

  public List<Member> members(String slug) {
    return jdbc.query(
        """
        select a.id, a.email, m.role
        from memberships m
        join locations l on l.id = m.location_id
        join accounts a on a.id = m.account_id
        where l.slug = ?
        order by a.email
        """,
        (rs, row) -> new Member(rs.getLong(1), rs.getString(2), rs.getString(3)),
        slug);
  }

  public void add(long accountId, String slug, String role) {
    Long locationId = id("select id from locations where slug = ?", slug);
    Long organizationId =
        jdbc.query("select organization_id from locations where slug = ?", (rs, row) -> rs.getLong(1), slug)
            .stream()
            .findFirst()
            .orElse(null);
    if (locationId == null || organizationId == null) {
      throw new IllegalStateException("Unknown location");
    }
    jdbc.update(
        """
        insert into memberships (account_id, organization_id, location_id, role)
        values (?, ?, ?, ?)
        """,
        accountId,
        organizationId,
        locationId,
        role);
  }

  public int ownerCount(String slug) {
    Integer count =
        jdbc.queryForObject(
            """
            select count(*)
            from memberships m
            join locations l on l.id = m.location_id
            where l.slug = ? and m.role = 'owner'
            """,
            Integer.class,
            slug);
    return count == null ? 0 : count;
  }

  public void setRole(long accountId, String slug, String role) {
    jdbc.update(
        """
        update memberships
        set role = ?
        where account_id = ?
          and location_id = (select id from locations where slug = ?)
        """,
        role,
        accountId,
        slug);
  }

  public boolean remove(long accountId, String slug) {
    int deleted =
        jdbc.update(
            """
            delete from memberships
            where account_id = ?
              and location_id = (select id from locations where slug = ?)
            """,
            accountId,
            slug);
    return deleted > 0;
  }

  public record Member(long accountId, String email, String role) {}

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
