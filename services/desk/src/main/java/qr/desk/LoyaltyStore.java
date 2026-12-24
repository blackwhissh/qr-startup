package qr.desk;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * QR-91 demonstration wallet. Opt-in is required. A second visit on the same day does not count.
 * Break-even rows are labeled demonstration venues, not owner evidence.
 */
@Repository
public class LoyaltyStore {
  public static final int REWARD_AFTER = 5;

  private final JdbcTemplate jdbc;
  private final SecureRandom random = new SecureRandom();

  public record Wallet(String token, String slug, int visits, boolean redeemed) {
    public boolean rewardReady() {
      return visits >= REWARD_AFTER && !redeemed;
    }
  }

  public record BreakEven(String venue, int rewardCostCents, int marginCents, int visits) {}

  public LoyaltyStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public String optIn(String slug) {
    byte[] bytes = new byte[8];
    random.nextBytes(bytes);
    String token = HexFormat.of().formatHex(bytes);
    jdbc.update(
        "insert into loyalty_wallets (token, slug, visits, redeemed) values (?, ?, 0, false)", token, slug);
    return token;
  }

  public Wallet wallet(String slug, String token) {
    List<Wallet> rows =
        jdbc.query(
            "select token, slug, visits, redeemed from loyalty_wallets where token = ? and slug = ?",
            (rs, n) ->
                new Wallet(
                    rs.getString("token"),
                    rs.getString("slug"),
                    rs.getInt("visits"),
                    rs.getBoolean("redeemed")),
            token == null ? "" : token.trim(),
            slug);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public boolean visit(String slug, String token) {
    Wallet wallet = wallet(slug, token);
    if (wallet == null) return false;
    String day = LocalDate.now(ZoneOffset.UTC).toString();
    Integer seen =
        jdbc.queryForObject(
            "select count(*) from loyalty_days where token = ? and visit_day = ?",
            Integer.class,
            wallet.token(),
            day);
    if (seen != null && seen > 0) return false;
    jdbc.update("insert into loyalty_days (token, visit_day) values (?, ?)", wallet.token(), day);
    jdbc.update("update loyalty_wallets set visits = visits + 1 where token = ? and slug = ?", wallet.token(), slug);
    return true;
  }

  public boolean redeem(String slug, String token) {
    Wallet wallet = wallet(slug, token);
    if (wallet == null || !wallet.rewardReady()) return false;
    jdbc.update("update loyalty_wallets set redeemed = true where token = ? and slug = ?", wallet.token(), slug);
    return true;
  }

  public void loadSample(String slug) {
    Integer existing =
        jdbc.queryForObject("select count(*) from loyalty_samples where slug = ?", Integer.class, slug);
    if (existing != null && existing > 0) return;
    insertSample(slug, "Demonstration venue A", 400, 100);
    insertSample(slug, "Demonstration venue B", 300, 150);
    insertSample(slug, "Demonstration venue C", 500, 100);
  }

  public List<BreakEven> samples(String slug) {
    return jdbc.query(
        """
        select venue_label, reward_cost_cents, margin_cents from loyalty_samples
        where slug = ? order by venue_label
        """,
        (rs, n) -> {
          int cost = rs.getInt("reward_cost_cents");
          int margin = rs.getInt("margin_cents");
          int visits = margin <= 0 ? 0 : (cost + margin - 1) / margin;
          return new BreakEven(rs.getString("venue_label"), cost, margin, visits);
        },
        slug);
  }

  private void insertSample(String slug, String venue, int cost, int margin) {
    jdbc.update(
        """
        insert into loyalty_samples (slug, venue_label, reward_cost_cents, margin_cents)
        values (?, ?, ?, ?)
        """,
        slug,
        venue,
        cost,
        margin);
  }
}
