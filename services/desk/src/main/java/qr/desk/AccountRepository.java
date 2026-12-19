package qr.desk;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {
  private final JdbcTemplate jdbc;
  private final MembershipRepository memberships;

  public AccountRepository(JdbcTemplate jdbc, MembershipRepository memberships) {
    this.jdbc = jdbc;
    this.memberships = memberships;
  }

  public Optional<Account> findByEmail(String email) {
    return one(
        "select id, email, password_hash, role, company_slug, company_name, session_version from accounts where email = ?",
        email);
  }

  public Optional<Account> findById(long id) {
    return one(
        "select id, email, password_hash, role, company_slug, company_name, session_version from accounts where id = ?",
        id);
  }

  public Optional<Account> findOwner(String slug) {
    return one(
        """
        select id, email, password_hash, role, company_slug, company_name, session_version
        from accounts
        where company_slug = ? and role = 'owner'
        """,
        slug);
  }

  public void saveOperator(String email, String passwordHash) {
    Optional<Account> existing = findByEmail(email);
    if (existing.isPresent()) {
      if (!existing.get().operator()) {
        throw new IllegalStateException("Operator email is already used by a business owner");
      }
      jdbc.update(
          "update accounts set password_hash = ?, role = 'operator', company_slug = null, company_name = null, email_verified = true where id = ?",
          passwordHash,
          existing.get().id());
      return;
    }
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
        values (?, ?, 'operator', null, null, ?, 0, true)
        """,
        email,
        passwordHash,
        System.currentTimeMillis());
  }

  public void insertOwner(String email, String passwordHash, String slug, String name) {
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
        values (?, ?, 'owner', ?, ?, ?, 0, true)
        """,
        email,
        passwordHash,
        slug,
        name,
        System.currentTimeMillis());
    findOwner(slug).ifPresent(owner -> memberships.attachOwner(owner.id(), slug, name));
  }

  public void updatePassword(long id, String passwordHash) {
    jdbc.update("update accounts set password_hash = ? where id = ?", passwordHash, id);
  }

  public void bumpSession(long id) {
    jdbc.update("update accounts set session_version = session_version + 1 where id = ?", id);
  }

  public boolean closed(long id) {
    Boolean value = jdbc.query("select closed from accounts where id = ?", rs -> rs.next() && rs.getBoolean(1), id);
    return Boolean.TRUE.equals(value);
  }

  public void markClosed(long id) {
    jdbc.update("update accounts set closed = true where id = ?", id);
  }

  public boolean verified(long id) {
    Boolean value =
        jdbc.query("select email_verified from accounts where id = ?", rs -> rs.next() && rs.getBoolean(1), id);
    return Boolean.TRUE.equals(value);
  }

  public void markVerified(long id) {
    jdbc.update("update accounts set email_verified = true where id = ?", id);
  }

  public void insertSignup(String email, String passwordHash) {
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
        values (?, ?, 'owner', null, null, ?, 0, false)
        """,
        email,
        passwordHash,
        System.currentTimeMillis());
  }

  public void attachCompany(long accountId, String slug, String name) {
    jdbc.update(
        "update accounts set company_slug = ?, company_name = ?, role = 'owner' where id = ?",
        slug,
        name,
        accountId);
    memberships.attachOwner(accountId, slug, name);
  }

  public void insertMember(String email, String passwordHash, String slug, String name) {
    jdbc.update(
        """
        insert into accounts (email, password_hash, role, company_slug, company_name, created_at, session_version, email_verified)
        values (?, ?, 'member', ?, ?, ?, 0, true)
        """,
        email,
        passwordHash,
        slug,
        name,
        System.currentTimeMillis());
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
        null,
        rs.getString("company_slug"),
        rs.getString("company_name"),
        rs.getInt("session_version"));
  }
}
