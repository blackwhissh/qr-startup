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
        select id, company_slug, location_slug, campaign, label, destination, paused, revision
        from placements where company_slug = ? order by created_at, id
        """,
        (rs, row) -> map(rs),
        slug);
  }

  public Optional<Placement> find(String id) {
    if (id == null || !SAFE_ID.matcher(id).matches()) return Optional.empty();
    List<Placement> rows =
        jdbc.query(
            """
            select id, company_slug, location_slug, campaign, label, destination, paused, revision
            from placements where id = ?
            """,
            (rs, row) -> map(rs),
            id);
    return rows.stream().findFirst();
  }

  public Placement create(String slug, String kind, String campaign, String label) {
    String entry = entryFor(kind);
    String cleanCampaign = cleanCampaign(campaign);
    String cleanLabel = cleanLabel(label);
    String id = nextId();
    String destination = destination(slug, entry, id);
    jdbc.update(
        """
        insert into placements
          (id, company_slug, location_slug, campaign, label, destination, paused, revision, created_at)
        values (?, ?, ?, ?, ?, ?, false, 1, ?)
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
    Placement current = owned(slug, id);
    jdbc.update("update placements set paused = ? where id = ? and company_slug = ?", paused, current.id(), slug);
    return find(id).orElseThrow();
  }

  public Placement reassign(String slug, String id, String kind, String campaign, String label) {
    Placement current = owned(slug, id);
    String entry = entryFor(kind);
    String cleanCampaign = cleanCampaign(campaign);
    String cleanLabel = cleanLabel(label);
    String destination = destination(slug, entry, current.id());
    jdbc.update(
        """
        update placements
        set campaign = ?, label = ?, destination = ?, revision = revision + 1
        where id = ? and company_slug = ?
        """,
        cleanCampaign,
        cleanLabel,
        destination,
        current.id(),
        slug);
    return find(id).orElseThrow();
  }

  public static boolean safeDestination(String destination) {
    if (destination == null || !destination.startsWith("/") || destination.startsWith("//")) return false;
    if (destination.contains("\\") || destination.contains("://")) return false;
    return destination.startsWith("/?brand=");
  }

  private Placement owned(String slug, String id) {
    Placement current = find(id).orElseThrow(() -> new BusinessService.ManageException("That code was not found."));
    if (!slug.equals(current.companySlug())) {
      throw new BusinessService.ManageException("That code belongs to another business.");
    }
    return current;
  }

  private static String cleanCampaign(String campaign) {
    String clean = campaign == null ? "" : campaign.trim().toLowerCase();
    if (!CAMPAIGN.matcher(clean).matches()) {
      throw new BusinessService.ManageException("Use a short campaign name with letters, numbers, or dashes.");
    }
    return clean;
  }

  private static String cleanLabel(String label) {
    String clean = label == null ? "" : label.trim();
    if (clean.isBlank() || clean.length() > 80) {
      throw new BusinessService.ManageException("Name this placement, for example Table 4.");
    }
    return clean;
  }

  private static String destination(String slug, String entry, String id) {
    String destination = "/?brand=" + slug + "&entry=" + entry + "&placement=" + id;
    if (!safeDestination(destination)) {
      throw new BusinessService.ManageException("That placement destination is not allowed.");
    }
    return destination;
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

  private static Placement map(java.sql.ResultSet rs) throws java.sql.SQLException {
    return new Placement(
        rs.getString("id"),
        rs.getString("company_slug"),
        rs.getString("location_slug"),
        rs.getString("campaign"),
        rs.getString("label"),
        rs.getString("destination"),
        rs.getBoolean("paused"),
        rs.getInt("revision"));
  }

  public record Placement(
      String id,
      String companySlug,
      String locationSlug,
      String campaign,
      String label,
      String destination,
      boolean paused,
      int revision) {}
}
