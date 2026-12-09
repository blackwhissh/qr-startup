package qr.content;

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
        "select id, slug, name, category, timezone, locale from companies order by name",
        (rs, row) -> map(rs));
  }

  public Optional<Company> findBySlug(String slug) {
    return jdbc
        .query(
            "select id, slug, name, category, timezone, locale from companies where slug = ?",
            (rs, row) -> map(rs),
            slug)
        .stream()
        .findFirst();
  }

  public void upsertSeed(String slug, String name, String category, String timezone, String locale) {
    Integer count = jdbc.queryForObject("select count(*) from companies where slug = ?", Integer.class, slug);
    if (count != null && count > 0) return;
    insert(slug, name, category, timezone, locale);
  }

  public long insert(String slug, String name, String category, String timezone, String locale) {
    jdbc.update(
        "insert into companies (slug, name, category, timezone, locale) values (?, ?, ?, ?, ?)",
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

  public void delete(String slug) {
    jdbc.update("delete from companies where slug = ?", slug);
  }

  private static Company map(ResultSet rs) throws SQLException {
    return new Company(
        rs.getLong("id"),
        rs.getString("slug"),
        rs.getString("name"),
        rs.getString("category"),
        rs.getString("timezone"),
        rs.getString("locale"));
  }
}
