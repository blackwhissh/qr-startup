package qr.desk;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CreateRequestRepository {
  static final String STATUS_STARTED = "started";
  static final String STATUS_COMPLETE = "complete";

  private final JdbcTemplate jdbc;

  public CreateRequestRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Optional<CreateRequest> find(String requestKey) {
    List<CreateRequest> rows =
        jdbc.query(
            """
            select request_key, email, slug, company_name, password_hash, password_reveal, warning, status, created_at
            from create_requests
            where request_key = ?
            """,
            (rs, row) -> map(rs),
            requestKey);
    return rows.stream().findFirst();
  }

  public void start(String requestKey, String email) {
    jdbc.update(
        """
        insert into create_requests (request_key, email, slug, company_name, password_hash, password_reveal, warning, status, created_at)
        values (?, ?, null, null, null, null, null, ?, ?)
        """,
        requestKey,
        email,
        STATUS_STARTED,
        System.currentTimeMillis());
  }

  public void rememberContent(String requestKey, String slug, String companyName, String warning) {
    jdbc.update(
        """
        update create_requests
        set slug = ?, company_name = ?, warning = ?
        where request_key = ?
        """,
        slug,
        companyName,
        warning == null ? "" : warning,
        requestKey);
  }

  public void rememberPassword(String requestKey, String passwordHash, String passwordReveal) {
    jdbc.update(
        """
        update create_requests
        set password_hash = ?, password_reveal = ?
        where request_key = ?
        """,
        passwordHash,
        passwordReveal,
        requestKey);
  }

  public void markComplete(String requestKey) {
    jdbc.update(
        "update create_requests set status = ? where request_key = ?",
        STATUS_COMPLETE,
        requestKey);
  }

  private static CreateRequest map(ResultSet rs) throws SQLException {
    return new CreateRequest(
        rs.getString("request_key"),
        rs.getString("email"),
        rs.getString("slug"),
        rs.getString("company_name"),
        rs.getString("password_hash"),
        rs.getString("password_reveal"),
        rs.getString("warning"),
        rs.getString("status"),
        rs.getLong("created_at"));
  }

  public record CreateRequest(
      String requestKey,
      String email,
      String slug,
      String companyName,
      String passwordHash,
      String passwordReveal,
      String warning,
      String status,
      long createdAt) {
    boolean complete() {
      return STATUS_COMPLETE.equals(status);
    }

    boolean hasContent() {
      return slug != null && !slug.isBlank();
    }

    boolean hasPassword() {
      return passwordReveal != null && !passwordReveal.isBlank() && passwordHash != null && !passwordHash.isBlank();
    }
  }
}
