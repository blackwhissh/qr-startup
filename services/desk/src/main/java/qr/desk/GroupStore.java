package qr.desk;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** QR-80: expiring group shortlist. Dietary notes are not stored. */
@Repository
public class GroupStore {
  private static final long TTL_MS = 4 * 60 * 60 * 1000L;
  private final JdbcTemplate jdbc;
  private final SecureRandom random = new SecureRandom();

  public record Board(String token, String slug, String status, long expiresAt) {}

  public record Vote(String dishId, int votes) {}

  public GroupStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public String open(String slug) {
    byte[] bytes = new byte[12];
    random.nextBytes(bytes);
    String token = HexFormat.of().formatHex(bytes);
    long now = System.currentTimeMillis();
    jdbc.update(
        "insert into group_boards (token, slug, status, expires_at) values (?, ?, 'open', ?)",
        token,
        slug,
        now + TTL_MS);
    return token;
  }

  public Board board(String token) {
    List<Board> rows =
        jdbc.query(
            "select token, slug, status, expires_at from group_boards where token = ?",
            (rs, n) ->
                new Board(rs.getString("token"), rs.getString("slug"), rs.getString("status"), rs.getLong("expires_at")),
            token);
    if (rows.isEmpty()) return null;
    Board board = rows.getFirst();
    if (!"open".equals(board.status()) || board.expiresAt() < System.currentTimeMillis()) return null;
    return board;
  }

  public boolean revoke(String slug, String token) {
    return jdbc.update(
            "update group_boards set status = 'revoked' where slug = ? and token = ? and status = 'open'", slug, token)
        > 0;
  }

  public boolean vote(String token, String voter, String dishId) {
    Board board = board(token);
    if (board == null || voter == null || voter.isBlank() || dishId == null || !dishId.matches("[a-z0-9-]{1,40}")) {
      return false;
    }
    Integer existing =
        jdbc.queryForObject(
            "select count(*) from group_votes where token = ? and voter = ?", Integer.class, token, voter.trim());
    if (existing != null && existing > 0) {
      jdbc.update("update group_votes set dish_id = ? where token = ? and voter = ?", dishId, token, voter.trim());
      return true;
    }
    jdbc.update("insert into group_votes (token, voter, dish_id) values (?, ?, ?)", token, voter.trim(), dishId);
    return true;
  }

  public List<Vote> tally(String token) {
    if (board(token) == null) return List.of();
    return jdbc.query(
        "select dish_id, count(*) as votes from group_votes where token = ? group by dish_id order by votes desc, dish_id",
        (rs, n) -> new Vote(rs.getString("dish_id"), rs.getInt("votes")),
        token);
  }
}
