package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** QR-80: revoked links fail, and a second vote from the same guest replaces the first. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-group;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class GroupDiningTest {
  @Autowired private GroupStore groups;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void revokedLinkFailsAndDuplicateVoteIsReplaced() {
    String token = groups.open("group-cafe");
    assertThat(groups.board(token)).isNotNull();
    assertThat(groups.vote(token, "guest-a", "espresso")).isTrue();
    assertThat(groups.vote(token, "guest-a", "soup")).isTrue();
    assertThat(groups.tally(token)).hasSize(1);
    assertThat(groups.tally(token).getFirst().dishId()).isEqualTo("soup");
    assertThat(groups.tally(token).getFirst().votes()).isEqualTo(1);

    assertThat(groups.revoke("group-cafe", token)).isTrue();
    assertThat(groups.board(token)).isNull();
    assertThat(groups.vote(token, "guest-b", "espresso")).isFalse();

    String expired = groups.open("group-cafe");
    jdbc.update("update group_boards set expires_at = ? where token = ?", 1L, expired);
    assertThat(groups.board(expired)).isNull();
  }
}
