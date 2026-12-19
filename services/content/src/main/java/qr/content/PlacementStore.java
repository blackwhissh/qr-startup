package qr.content;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PlacementStore {
  private static final Pattern SAFE_ID = Pattern.compile("[a-z0-9]{12}");
  private static final Pattern CAMPAIGN = Pattern.compile("[a-z0-9-]{1,40}");
  private final JdbcTemplate jdbc;
  private final SecureRandom random = new SecureRandom();

  public PlacementStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<Placement> list(String slug) {
    return jdbc.query(
        """
        select id, company_slug, location_slug, campaign, label, destination, paused
        from placements where company_slug = ? order by created_at, id
        """,
        (rs, row) ->
            new Placement(
                rs.getString("id"),
                rs.getString("company_slug"),
                rs.getString("location_slug"),
                rs.getString("campaign"),
                rs.getString("label"),
                rs.getString("destination"),
                rs.getBoolean("paused")),
        slug);
  }

  public Optional<Placement> find(String id) {
    if (id == null || !SAFE_ID.matcher(id).matches()) return Optional.empty();
    List<Placement> rows =
        jdbc.query(
            """
            select id, company_slug, location_slug, campaign, label, destination, paused
            from placements where id = ?
            """,
            (rs, row) ->
                new Placement(
                    rs.getString("id"),
                    rs.getString("company_slug"),
                    rs.getString("location_slug"),
                    rs.getString("campaign"),
                    rs.getString("label"),
                    rs.getString("destination"),
                    rs.getBoolean("paused")),
            id);
    return rows.stream().findFirst();
  }

  public Placement create(String slug, String kind, String campaign, String label) {
    String entry = entryFor(kind);
    String cleanCampaign = campaign == null ? "" : campaign.trim().toLowerCase();
    String cleanLabel = label == null ? "" : label.trim();
    if (!CAMPAIGN.matcher(cleanCampaign).matches()) {
      throw new BusinessService.ManageException("Use a short campaign name with letters, numbers, or dashes.");
    }
    if (cleanLabel.isBlank() || cleanLabel.length() > 80) {
      throw new BusinessService.ManageException("Name this placement, for example Table 4.");
    }
    String id = nextId();
    String destination =
        "/?brand=" + slug + "&entry=" + entry + "&placement=" + id;
    if (!safeDestination(destination)) {
      throw new BusinessService.ManageException("That placement destination is not allowed.");
    }
    jdbc.update(
        """
        insert into placements
          (id, company_slug, location_slug, campaign, label, destination, paused, created_at)
        values (?, ?, ?, ?, ?, ?, false, ?)
        """,
        id,
        slug,
        slug,
        cleanCampaign,
        cleanLabel,
        destination,
        Timestamp.from(Instant.now()));
    return find(id).orElseThrow();
  }

  public Placement setPaused(String slug, String id, boolean paused) {
    Placement current = find(id).orElseThrow(() -> new BusinessService.ManageException("That code was not found."));
    if (!slug.equals(current.companySlug())) {
      throw new BusinessService.ManageException("That code belongs to another business.");
    }
    jdbc.update("update placements set paused = ? where id = ? and company_slug = ?", paused, id, slug);
    return find(id).orElseThrow();
  }

  public static boolean safeDestination(String destination) {
    if (destination == null || !destination.startsWith("/") || destination.startsWith("//")) return false;
    if (destination.contains("\\") || destination.contains("://")) return false;
    return destination.startsWith("/?brand=");
  }

  private static String entryFor(String kind) {
    if ("bill".equals(kind)) return "review";
    if ("table".equals(kind)) return "menu";
    throw new BusinessService.ManageException("Choose a table card or a bill card.");
  }

  private String nextId() {
    byte[] bytes = new byte[6];
    random.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  public record Placement(
      String id,
      String companySlug,
      String locationSlug,
      String campaign,
      String label,
      String destination,
      boolean paused) {}
}
