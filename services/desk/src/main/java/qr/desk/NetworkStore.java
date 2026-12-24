package qr.desk;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * QR-89 demonstration discovery. A venue appears only after it opts in. The listing carries a public
 * name and slug. No shared visitor id is stored.
 */
@Repository
public class NetworkStore {
  private final JdbcTemplate jdbc;

  public record Listing(String slug, String publicName, boolean optedIn, boolean sample) {}

  public NetworkStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void loadSample(String slug, String publicName) {
    Listing current = current(slug);
    if (current != null && current.sample()) return;
    save(slug, publicName == null || publicName.isBlank() ? slug : publicName, true, true);
  }

  public void save(String slug, String publicName, boolean optedIn, boolean sample) {
    String name = publicName == null ? "" : publicName.trim();
    if (name.isEmpty()) name = slug;
    jdbc.update("delete from network_listings where slug = ?", slug);
    jdbc.update(
        "insert into network_listings (slug, public_name, opted_in, sample) values (?, ?, ?, ?)",
        slug,
        name,
        optedIn,
        sample);
  }

  public Listing current(String slug) {
    List<Listing> rows =
        jdbc.query(
            "select slug, public_name, opted_in, sample from network_listings where slug = ?",
            (rs, n) ->
                new Listing(
                    rs.getString("slug"),
                    rs.getString("public_name"),
                    rs.getBoolean("opted_in"),
                    rs.getBoolean("sample")),
            slug);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public List<Listing> discover() {
    return jdbc.query(
        """
        select slug, public_name, opted_in, sample from network_listings
        where opted_in = true order by public_name, slug
        """,
        (rs, n) ->
            new Listing(
                rs.getString("slug"),
                rs.getString("public_name"),
                rs.getBoolean("opted_in"),
                rs.getBoolean("sample")));
  }
}
