package qr.analytics;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Optional sample history for Linden, written as the same event rows the guest page posts.
 * Disabled by default so live startups do not fabricate restaurant visits (QR-23). Enable with
 * {@code analytics.demo-fixtures=true}.
 */
@Component
@Order(10)
@ConditionalOnProperty(name = "analytics.demo-fixtures", havingValue = "true")
public class VisitSeeder implements ApplicationRunner {
  private static final Logger log = LoggerFactory.getLogger(VisitSeeder.class);
  private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
  private static final int DAYS = 56;

  private final JdbcTemplate jdbc;
  private final CompanyRepository companies;
  private final ReviewSyncService reviews;

  public VisitSeeder(JdbcTemplate jdbc, CompanyRepository companies, ReviewSyncService reviews) {
    this.jdbc = jdbc;
    this.companies = companies;
    this.reviews = reviews;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    Company cafe = companies.findBySlug("cafe").orElse(null);
    if (cafe == null) return;
    reviews.ensureFixture(cafe);
    Integer existing =
        jdbc.queryForObject(
            """
            select count(*) from events
            where company_id = ? and (actor like 'seed-%' or actor like 'reg-%')
            """,
            Integer.class,
            cafe.id());
    if (existing != null && existing > 0) {
      log.info("Linden already has {} seeded visits; leaving them in place", existing);
      return;
    }

    Random random = new Random(20261201L);
    List<Guest> regulars = new ArrayList<>();
    for (int i = 0; i < 48; i += 1) {
      regulars.add(
          new Guest(
              String.format("reg-%04d", 1000 + i),
              random.nextDouble() < 0.1 ? "desk" : "phone",
              random.nextDouble() < 0.08 ? "en" : "de"));
    }

    ZonedDateTime now = ZonedDateTime.now(BERLIN);
    LocalDate today = now.toLocalDate();
    LocalDate start = today.minusDays(DAYS - 1L);
    Map<String, Long> lastSeen = new HashMap<>();
    List<Stored> rows = new ArrayList<>();
    int visitNumber = 0;

    for (LocalDate day = start; !day.isAfter(today); day = day.plusDays(1)) {
      int index = (int) ChronoUnit.DAYS.between(start, day);
      double trend = 0.76 + 0.24 * index / (DAYS - 1.0);
      DayOfWeek dow = day.getDayOfWeek();
      int visits = (int) Math.round(46 * trend * weekdayWeight(dow)) + random.nextInt(7) - 3;
      if (visits < 18) visits = 18;
      for (int n = 0; n < visits; n += 1) {
        int minute = pickMinute(random, dow);
        ZonedDateTime at = day.atStartOfDay(BERLIN).plusMinutes(minute);
        if (!at.isBefore(now.minusSeconds(30))) continue;
        Guest guest = pickGuest(random, regulars, lastSeen, at.toInstant().toEpochMilli());
        if (!guest.id().startsWith("reg-")) {
          visitNumber += 1;
          guest = new Guest(String.format("seed-%08d", visitNumber), guest.device(), guest.language());
        }
        lastSeen.put(guest.id(), at.toInstant().toEpochMilli());
        addVisit(rows, random, at, guest, minute);
      }
    }

    addLive(rows, random, now);
    insert(cafe.id(), rows);
    log.info("Seeded {} Linden events across {} days", rows.size(), DAYS);
  }

  private static void addVisit(List<Stored> rows, Random random, ZonedDateTime at, Guest guest, int minute) {
    boolean dinner = minute >= 17 * 60 + 30;
    boolean breakfast = minute < 11 * 60 + 30;
    double receiptChance = dinner ? 0.44 : breakfast ? 0.12 : 0.26;
    String placement = random.nextDouble() < receiptChance ? "review" : "menu";
    String device = guest.device();
    if (breakfast && "phone".equals(device) && random.nextDouble() < 0.16) device = "desk";
    rows.add(new Stored(at.toInstant().toEpochMilli(), "scan", guest.id(), placement, "", device, guest.language()));
    int delay = 15 + random.nextInt(90);
    for (String target : clicks(random, placement, guest.language())) {
      rows.add(
          new Stored(
              at.plusSeconds(delay).toInstant().toEpochMilli(),
              "click",
              guest.id(),
              placement,
              target,
              device,
              guest.language()));
      delay += 20 + random.nextInt(70);
    }
  }

  private static void addLive(List<Stored> rows, Random random, ZonedDateTime now) {
    String[] placements = {"menu", "menu", "menu", "review"};
    String[] targets = {"", "", "reserve", "review"};
    for (int i = 0; i < 4; i += 1) {
      ZonedDateTime at = now.minusSeconds(40L + random.nextInt(180));
      String id = String.format("seed-live%02d", i + 1);
      String placement = placements[i];
      rows.add(new Stored(at.toInstant().toEpochMilli(), "scan", id, placement, "", "phone", i == 2 ? "en" : "de"));
      if (!targets[i].isEmpty()) {
        rows.add(
            new Stored(
                at.plusSeconds(20).toInstant().toEpochMilli(),
                "click",
                id,
                placement,
                targets[i],
                "phone",
                i == 2 ? "en" : "de"));
      }
    }
  }

  private static Guest pickGuest(Random random, List<Guest> regulars, Map<String, Long> lastSeen, long at) {
    if (random.nextDouble() < 0.2) {
      Guest regular = regulars.get(random.nextInt(regulars.size()));
      Long previous = lastSeen.get(regular.id());
      if (previous == null || at - previous > 4 * 3_600_000L) return regular;
    }
    String device = random.nextDouble() < 0.88 ? "phone" : "desk";
    String language = random.nextDouble() < 0.11 ? "en" : "de";
    return new Guest("pending", device, language);
  }

  private static List<String> clicks(Random random, String placement, String language) {
    double roll = random.nextDouble();
    if ("review".equals(placement)) {
      if (roll < 0.32) return List.of();
      if (roll < 0.84) return List.of("review");
      if (roll < 0.93) return List.of("review", "call");
      return List.of("call");
    }
    if ("en".equals(language) && roll < 0.2) return List.of("directions");
    if (roll < 0.64) return List.of();
    if (roll < 0.78) return List.of("reserve");
    if (roll < 0.86) return List.of("call");
    if (roll < 0.92) return List.of("directions");
    if (roll < 0.96) return List.of("review");
    if (roll < 0.985) return List.of("reserve", "directions");
    return List.of("link");
  }

  private static double weekdayWeight(DayOfWeek dow) {
    return switch (dow) {
      case MONDAY -> 0.7;
      case TUESDAY -> 0.88;
      case WEDNESDAY -> 0.96;
      case THURSDAY -> 1.02;
      case FRIDAY -> 1.32;
      case SATURDAY -> 1.46;
      case SUNDAY -> 1.08;
    };
  }

  private static int pickMinute(Random random, DayOfWeek dow) {
    int open = dow == DayOfWeek.SUNDAY ? 9 : 8;
    int close = dow == DayOfWeek.FRIDAY || dow == DayOfWeek.SATURDAY ? 23 : 22;
    int[] weight = new int[24];
    weight[8] = 4;
    weight[9] = 6;
    weight[10] = 5;
    weight[11] = 4;
    weight[12] = 10;
    weight[13] = 12;
    weight[14] = 8;
    weight[15] = 3;
    weight[16] = 2;
    weight[17] = 4;
    weight[18] = 9;
    weight[19] = 12;
    weight[20] = 10;
    weight[21] = 6;
    weight[22] = 3;
    int total = 0;
    for (int hour = open; hour < close; hour += 1) total += weight[hour];
    int roll = random.nextInt(total);
    int hour = open;
    for (; hour < close; hour += 1) {
      roll -= weight[hour];
      if (roll < 0) break;
    }
    return hour * 60 + random.nextInt(60);
  }

  private void insert(long companyId, List<Stored> rows) {
    String sql =
        """
        insert into events (occurred_at, company_id, name, actor, placement, target, device, language)
        values (?, ?, ?, ?, ?, ?, ?, ?)
        """;
    int size = 400;
    for (int offset = 0; offset < rows.size(); offset += size) {
      int from = offset;
      int count = Math.min(size, rows.size() - from);
      jdbc.batchUpdate(
          sql,
          new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int index) throws SQLException {
              Stored row = rows.get(from + index);
              ps.setLong(1, row.at());
              ps.setLong(2, companyId);
              ps.setString(3, row.name());
              ps.setString(4, row.actor());
              ps.setString(5, row.placement());
              ps.setString(6, row.target());
              ps.setString(7, row.device());
              ps.setString(8, row.language());
            }

            @Override
            public int getBatchSize() {
              return count;
            }
          });
    }
  }

  private record Guest(String id, String device, String language) {}

  private record Stored(
      long at, String name, String actor, String placement, String target, String device, String language) {}
}
