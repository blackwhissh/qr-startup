package qr.analytics;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** QR-63: mock expiry refreshes once, revoke stops sync, stored rows hide the token. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:analytics-google;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "internal.token=test-internal-token",
      "karte.google.mock=true",
      "karte.google.key=test-google-key"
    })
class GoogleConnectionTest {
  @Autowired private GoogleConnectionService connections;
  @Autowired private ReviewSyncService sync;
  @Autowired private CompanyRepository companies;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void expiredAccessRefreshesOnceAndRevokeDisablesSync() {
    companies.insert("google-cafe", "Google Cafe", "cafe", "Europe/Berlin", "de");
    connections.connect(
        "google-cafe",
        "acct-1",
        "loc-1",
        "refresh-secret-value",
        "access-secret-value",
        Instant.now().toEpochMilli() - 1_000);
    String cipher =
        jdbc.queryForObject(
            "select refresh_cipher from google_connections where company_id = (select id from companies where slug = 'google-cafe')",
            String.class);
    assertThat(cipher).doesNotContain("refresh-secret-value");

    String first = connections.freshAccess("google-cafe");
    String second = connections.freshAccess("google-cafe");
    assertThat(first).isEqualTo(second);
    assertThat(connections.status("google-cafe").get("refreshCount")).isEqualTo(1);
    assertThat(connections.status("google-cafe").toString()).doesNotContain("refresh-secret-value");
    assertThat(connections.status("google-cafe").toString()).doesNotContain(first);

    connections.revoke("google-cafe");
    ReviewSyncService.SyncResult result = sync.sync("google-cafe");
    assertThat(result.disconnected()).isTrue();
    assertThat(connections.status("google-cafe").get("syncEnabled")).isEqualTo(false);
  }
}
