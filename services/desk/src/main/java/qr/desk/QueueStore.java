package qr.desk;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** QR-72: anonymous waiting tokens. A guest sees only their own position. */
@Repository
public class QueueStore {
  public record Ticket(long id, String slug, String token, String state, long createdAt) {}

  public record View(String token, String state, int position, int waitMinutes) {}

  private final JdbcTemplate jdbc;
  private final SecureRandom random = new SecureRandom();

  public QueueStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Ticket join(String slug) {
    byte[] bytes = new byte[16];
    random.nextBytes(bytes);
    String token = HexFormat.of().formatHex(bytes);
    jdbc.update(
        "insert into queue_tokens (slug, token, state, created_at) values (?, ?, 'waiting', ?)",
        slug,
        token,
        System.currentTimeMillis());
    return find(slug, token);
  }

  public Ticket find(String slug, String token) {
    List<Ticket> rows =
        jdbc.query(
            "select id, slug, token, state, created_at from queue_tokens where slug = ? and token = ?",
            (rs, n) ->
                new Ticket(
                    rs.getLong("id"),
                    rs.getString("slug"),
                    rs.getString("token"),
                    rs.getString("state"),
                    rs.getLong("created_at")),
            slug,
            token);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public View view(String slug, String token) {
    Ticket ticket = find(slug, token);
    if (ticket == null) return null;
    if (!"waiting".equals(ticket.state())) return new View(token, ticket.state(), 0, 0);
    int position = 1;
    for (Ticket waiting : waiting(slug)) {
      if (waiting.token().equals(token)) break;
      position++;
    }
    return new View(token, "waiting", position, position * 5);
  }

  public boolean cancel(String slug, String token) {
    return close(slug, token, "cancelled");
  }

  public boolean serve(String slug, String token) {
    return close(slug, token, "served");
  }

  public List<Ticket> waiting(String slug) {
    return jdbc.query(
        "select id, slug, token, state, created_at from queue_tokens where slug = ? and state = 'waiting' order by created_at, id",
        (rs, n) ->
            new Ticket(
                rs.getLong("id"),
                rs.getString("slug"),
                rs.getString("token"),
                rs.getString("state"),
                rs.getLong("created_at")),
        slug);
  }

  private boolean close(String slug, String token, String state) {
    return jdbc.update(
            "update queue_tokens set state = ?, closed_at = ? where slug = ? and token = ? and state = 'waiting'",
            state,
            System.currentTimeMillis(),
            slug,
            token)
        > 0;
  }
}
