package qr.desk;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** QR-84: one time-limited campaign. Expiry returns the fallback page. */
@Repository
public class PromotionStore {
  private final JdbcTemplate jdbc;
  private final SecureRandom random = new SecureRandom();

  public record Campaign(String slug, String title, String offer, long endsAt, String fallback, String campaign) {}

  public record Counts(int actions, int redemptions) {}

  public PromotionStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void save(String slug, String title, String offer, long endsAt, String fallback, String campaign) {
    String safeFallback = fallback == null || !fallback.startsWith("/") ? "/?brand=" + slug + "&entry=menu" : fallback;
    jdbc.update("delete from promotions where slug = ?", slug);
    jdbc.update(
        "insert into promotions (slug, title, offer, ends_at, fallback, campaign) values (?, ?, ?, ?, ?, ?)",
        slug,
        title == null ? "" : title.trim(),
        offer == null ? "" : offer.trim(),
        endsAt,
        safeFallback,
        campaign == null ? "" : campaign.trim());
  }

  public Campaign current(String slug) {
    List<Campaign> rows =
        jdbc.query(
            "select slug, title, offer, ends_at, fallback, campaign from promotions where slug = ?",
            (rs, n) ->
                new Campaign(
                    rs.getString("slug"),
                    rs.getString("title"),
                    rs.getString("offer"),
                    rs.getLong("ends_at"),
                    rs.getString("fallback"),
                    rs.getString("campaign")),
            slug);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public boolean active(Campaign campaign, long now) {
    return campaign != null && now < campaign.endsAt();
  }

  public String fallback(String slug) {
    Campaign campaign = current(slug);
    if (campaign == null || campaign.fallback() == null || campaign.fallback().isBlank()) {
      return "/?brand=" + slug + "&entry=menu";
    }
    return campaign.fallback();
  }

  public String open(String slug, String placement) {
    Campaign campaign = current(slug);
    if (!active(campaign, System.currentTimeMillis())) return null;
    jdbc.update(
        "insert into promotion_actions (slug, placement, created_at) values (?, ?, ?)",
        slug,
        placement == null ? "" : placement.trim(),
        System.currentTimeMillis());
    byte[] bytes = new byte[6];
    random.nextBytes(bytes);
    String code = HexFormat.of().formatHex(bytes);
    jdbc.update(
        "insert into promotion_codes (code, slug, placement, redeemed) values (?, ?, ?, false)",
        code,
        slug,
        placement == null ? "" : placement.trim());
    return code;
  }

  public boolean redeem(String slug, String code) {
    Campaign campaign = current(slug);
    if (!active(campaign, System.currentTimeMillis())) return false;
    int updated =
        jdbc.update(
            "update promotion_codes set redeemed = true where code = ? and slug = ? and redeemed = false",
            code == null ? "" : code.trim(),
            slug);
    return updated == 1;
  }

  public Counts counts(String slug) {
    Integer actions = jdbc.queryForObject("select count(*) from promotion_actions where slug = ?", Integer.class, slug);
    Integer redemptions =
        jdbc.queryForObject(
            "select count(*) from promotion_codes where slug = ? and redeemed = true", Integer.class, slug);
    return new Counts(actions == null ? 0 : actions, redemptions == null ? 0 : redemptions);
  }
}
