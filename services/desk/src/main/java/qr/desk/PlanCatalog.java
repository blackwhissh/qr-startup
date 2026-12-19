package qr.desk;

import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Backend plan limits. Prices stay out of this catalog and out of the UI. */
@Component
public class PlanCatalog {
  static final Set<String> PLANS = Set.of("trial", "starter", "pro", "pilot");

  private final int trialLocations;
  private final int trialDays;
  private final int starterLocations;
  private final int proLocations;
  private final int pilotLocations;

  public PlanCatalog(
      @Value("${karte.plan.trial.locations:1}") int trialLocations,
      @Value("${karte.plan.trial.days:14}") int trialDays,
      @Value("${karte.plan.starter.locations:1}") int starterLocations,
      @Value("${karte.plan.pro.locations:5}") int proLocations,
      @Value("${karte.plan.pilot.locations:20}") int pilotLocations) {
    this.trialLocations = trialLocations;
    this.trialDays = trialDays;
    this.starterLocations = starterLocations;
    this.proLocations = proLocations;
    this.pilotLocations = pilotLocations;
  }

  public boolean known(String plan) {
    return plan != null && PLANS.contains(plan.trim().toLowerCase(Locale.ROOT));
  }

  public String normalize(String plan) {
    return plan == null ? "" : plan.trim().toLowerCase(Locale.ROOT);
  }

  public int locationLimit(String plan) {
    return switch (normalize(plan)) {
      case "trial" -> trialLocations;
      case "starter" -> starterLocations;
      case "pro" -> proLocations;
      case "pilot" -> pilotLocations;
      default -> 0;
    };
  }

  public int trialDays() {
    return trialDays;
  }
}
