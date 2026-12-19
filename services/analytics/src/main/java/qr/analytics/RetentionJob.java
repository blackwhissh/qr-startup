package qr.analytics;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Order(2)
@EnableScheduling
public class RetentionJob implements ApplicationRunner {
  private static final Logger log = LoggerFactory.getLogger(RetentionJob.class);
  private final PrivacyService privacy;

  public RetentionJob(PrivacyService privacy) {
    this.privacy = privacy;
  }

  @Override
  public void run(ApplicationArguments args) {
    expireQuietly();
  }

  @Scheduled(cron = "0 20 3 * * *")
  public void nightly() {
    expireQuietly();
  }

  private void expireQuietly() {
    try {
      var result = privacy.expire();
      log.info(
          "Privacy retention: eventsDeleted={} demoEventsDeleted={}",
          result.get("eventsDeleted"),
          result.get("demoEventsDeleted"));
    } catch (RuntimeException error) {
      log.warn("Privacy retention skipped: {}", error.getMessage());
    }
  }
}
