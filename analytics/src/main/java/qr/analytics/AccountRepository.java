package qr.analytics;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {
  private final JdbcTemplate jdbc;

  public AccountRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Optional<Account> findByEmail(String email) {
    return one(
        """
        select a.id, a.email, a.password_hash, a.role, a.company_id, c.slug, c.name
        from accounts a
        left join companies c on c.id = a.company_id
        where a.email = ?
        """,
        email);
  }

  public Optional<Account> findById(long id) {
    return one(
        """
        select a.id, a.email, a.password_hash, a.role, a.company_id, c.slug, c.name
        from accounts a
        left join companies c on c.id = a.company_id
        where a.id = ?
        """,
        id);
  }

  public Optional<Account> findOwner(long companyId) {
    return one(
        """
        select a.id, a.email, a.password_hash, a.role, a.company_id, c.slug, c.name
        from accounts a
        left join companies c on c.id = a.company_id
        where a.company_id = ? and a.role = 'owner'
        """,
        companyId);
  }

  public void saveOperator(String email, String passwordHash) {
    Optional<Account> existing = findByEmail(email);
    if (existing.isPresent()) {
      if (!existing.get().operator()) {
        throw new IllegalStateException("Operator email is already used by a business owner");
      }
      jdbc.update(
          "update accounts set password_hash = ?, role = 'operator', company_id = null where id = ?",
          passwordHash,
          existing.get().id());
      return;
    }
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_id, created_at)
        values (?, ?, 'operator', null, ?)
        """,
        email,
        passwordHash,
        System.currentTimeMillis());
  }

  public void insertOwner(String email, String passwordHash, long companyId) {
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_id, created_at)
        values (?, ?, 'owner', ?, ?)
        """,
        email,
        passwordHash,
        companyId,
        System.currentTimeMillis());
  }

  public void updatePassword(long id, String passwordHash) {
    jdbc.update("update accounts set password_hash = ? where id = ?", passwordHash, id);
  }

  private Optional<Account> one(String sql, Object id) {
    List<Account> rows = jdbc.query(sql, (rs, row) -> map(rs), id);
    return rows.stream().findFirst();
  }

  private static Account map(ResultSet rs) throws SQLException {
    return new Account(
        rs.getLong("id"),
        rs.getString("email"),
        rs.getString("password_hash"),
        rs.getString("role"),
        (Long) rs.getObject("company_id"),
        rs.getString("slug"),
        rs.getString("name"));
  }
}
