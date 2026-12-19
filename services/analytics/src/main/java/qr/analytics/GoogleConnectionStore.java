package qr.analytics;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class GoogleConnectionStore {
  private final JdbcTemplate jdbc;

  public GoogleConnectionStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Optional<Row> find(long companyId) {
    List<Row> rows =
        jdbc.query(
            """
            select company_id, account_id, location_id, refresh_cipher, access_cipher, access_expires_at, refresh_count, revoked
            from google_connections where company_id = ?
            """,
            (rs, n) ->
                new Row(
                    rs.getLong("company_id"),
                    rs.getString("account_id"),
                    rs.getString("location_id"),
                    rs.getString("refresh_cipher"),
                    rs.getString("access_cipher"),
                    rs.getLong("access_expires_at"),
                    rs.getInt("refresh_count"),
                    rs.getBoolean("revoked")),
            companyId);
    return rows.stream().findFirst();
  }

  public void save(Row row) {
    jdbc.update("delete from google_connections where company_id = ?", row.companyId());
    jdbc.update(
        """
        insert into google_connections
          (company_id, account_id, location_id, refresh_cipher, access_cipher, access_expires_at, refresh_count, revoked)
        values (?, ?, ?, ?, ?, ?, ?, ?)
        """,
        row.companyId(),
        row.accountId(),
        row.locationId(),
        row.refreshCipher(),
        row.accessCipher(),
        row.accessExpiresAt(),
        row.refreshCount(),
        row.revoked());
  }

  public record Row(
      long companyId,
      String accountId,
      String locationId,
      String refreshCipher,
      String accessCipher,
      long accessExpiresAt,
      int refreshCount,
      boolean revoked) {}
}
