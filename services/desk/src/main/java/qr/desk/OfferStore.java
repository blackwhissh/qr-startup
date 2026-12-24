package qr.desk;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * QR-88 single-venue surplus offer. The demonstration sample stays on one location. This is not a
 * public marketplace.
 */
@Repository
public class OfferStore {
  private final JdbcTemplate jdbc;

  public record Offer(
      String slug,
      String title,
      int priceCents,
      int costCents,
      boolean safetyReviewed,
      boolean cancelled,
      int claims,
      int cancellations,
      boolean sample) {}

  public OfferStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void loadSample(String slug) {
    if (current(slug) != null) return;
    jdbc.update(
        """
        insert into surplus_offers
          (slug, title, price_cents, cost_cents, safety_reviewed, cancelled, claims, cancellations, sample)
        values (?, 'Pastry box', 400, 150, false, false, 0, 0, true)
        """,
        slug);
  }

  public Offer current(String slug) {
    List<Offer> rows =
        jdbc.query(
            """
            select slug, title, price_cents, cost_cents, safety_reviewed, cancelled, claims, cancellations, sample
            from surplus_offers where slug = ?
            """,
            (rs, n) ->
                new Offer(
                    rs.getString("slug"),
                    rs.getString("title"),
                    rs.getInt("price_cents"),
                    rs.getInt("cost_cents"),
                    rs.getBoolean("safety_reviewed"),
                    rs.getBoolean("cancelled"),
                    rs.getInt("claims"),
                    rs.getInt("cancellations"),
                    rs.getBoolean("sample")),
            slug);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public boolean visible(Offer offer) {
    return offer != null && offer.safetyReviewed() && !offer.cancelled();
  }

  public void reviewSafety(String slug) {
    jdbc.update("update surplus_offers set safety_reviewed = true where slug = ?", slug);
  }

  public boolean claim(String slug) {
    Offer offer = current(slug);
    if (!visible(offer)) return false;
    jdbc.update("update surplus_offers set claims = claims + 1 where slug = ?", slug);
    return true;
  }

  public boolean cancelClaim(String slug) {
    Offer offer = current(slug);
    if (offer == null || offer.claims() <= offer.cancellations()) return false;
    jdbc.update("update surplus_offers set cancellations = cancellations + 1 where slug = ?", slug);
    return true;
  }

  public void cancelOffer(String slug) {
    jdbc.update("update surplus_offers set cancelled = true where slug = ?", slug);
  }

  public Integer marginCents(Offer offer) {
    if (offer == null) return null;
    int kept = Math.max(0, offer.claims() - offer.cancellations());
    return kept * (offer.priceCents() - offer.costCents());
  }
}
