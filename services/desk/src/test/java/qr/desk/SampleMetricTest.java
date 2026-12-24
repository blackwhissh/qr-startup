package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Demonstration samples are stored in the desk database and stay scoped to one location. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-samples;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class SampleMetricTest {
  @Autowired private SampleMetricStore samples;
  @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;

  @Test
  void samplesStayInTheDatabaseAndDoNotCrossLocations() {
    assertThat(samples.response("sample-cafe").inconclusive()).isTrue();

    samples.loadResponse("sample-cafe");
    samples.loadResponse("sample-cafe");
    samples.loadRetention("sample-cafe");
    samples.loadRetention("sample-cafe");
    samples.loadReview("sample-cafe");
    samples.loadReview("sample-cafe");

    assertThat(
            jdbc.queryForObject(
                "select count(*) from sample_response_events where slug = 'sample-cafe'", Integer.class))
        .isEqualTo(20);
    assertThat(samples.response("sample-cafe").onTime()).isEqualTo(16);
    assertThat(samples.response("sample-cafe").missed()).isEqualTo(4);
    assertThat(samples.response("sample-cafe").meets()).isTrue();
    assertThat(samples.response("other-cafe").inconclusive()).isTrue();

    assertThat(samples.retention("sample-cafe")).hasSize(2);
    assertThat(samples.retention("sample-cafe").getFirst().meets()).isTrue();
    assertThat(samples.retention("sample-cafe").get(1).meets()).isFalse();
    assertThat(samples.retention("other-cafe")).isEmpty();

    assertThat(samples.review("sample-cafe").matched()).isTrue();
    assertThat(samples.review("sample-cafe").revokedStopped()).isTrue();
    assertThat(samples.review("other-cafe")).isNull();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from sample_review_reads where slug = 'sample-cafe'", Integer.class))
        .isEqualTo(1);
  }
}
