package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * QR-18: timeout after each create write, then retry with the same request key, yields one company
 * and one usable owner login.
 */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-create-recovery;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class CompanyCreateRecoveryTest {
  private static final String REQUEST_KEY = "qr18requestkey0001aaaaaaaaaaaaaa";
  private static final String OWNER_EMAIL = "owner-recovery@example.test";

  @Autowired private BusinessService businesses;
  @Autowired private AccountRepository accounts;
  @Autowired private JdbcTemplate jdbc;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  private final Map<String, Company> bySlug = new ConcurrentHashMap<>();
  private final Map<String, CatalogClient.Created> byRequestKey = new ConcurrentHashMap<>();
  private final AtomicInteger contentCreates = new AtomicInteger();
  private final AtomicInteger analyticsCalls = new AtomicInteger();
  private final AtomicInteger companyIds = new AtomicInteger();
  private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

  @BeforeEach
  void setUp() {
    bySlug.clear();
    byRequestKey.clear();
    contentCreates.set(0);
    analyticsCalls.set(0);
    companyIds.set(0);
    jdbc.update("delete from create_requests");
    jdbc.update("delete from accounts where role = 'owner'");

    when(catalog.findBySlug(anyString()))
        .thenAnswer(invocation -> Optional.ofNullable(bySlug.get(invocation.getArgument(0, String.class))));
    when(catalog.create(any(BusinessService.Draft.class))).thenAnswer(invocation -> createOnce(invocation.getArgument(0)));
    doAnswer(
            invocation -> {
              analyticsCalls.incrementAndGet();
              return null;
            })
        .when(analytics)
        .register(anyString(), anyString(), anyString(), anyString(), anyString());
  }

  @Test
  void timeoutAfterContentThenRetryKeepsOneCompanyAndOwner() {
    AtomicInteger attempts = new AtomicInteger();
    when(catalog.create(any(BusinessService.Draft.class)))
        .thenAnswer(
            invocation -> {
              BusinessService.Draft draft = invocation.getArgument(0);
              CatalogClient.Created created = createOnce(draft);
              if (attempts.incrementAndGet() == 1) {
                // Content wrote; response never reached desk.
                throw new BusinessService.ManageException("The page service could not complete that request.");
              }
              return created;
            });

    BusinessService.Draft draft = sampleDraft();
    try {
      businesses.create(draft);
    } catch (BusinessService.ManageException ignored) {
      // interrupted after content write
    }

    BusinessService.Result result = businesses.create(draft);
    assertThat(contentCreates.get()).isEqualTo(1);
    assertThat(bySlug).hasSize(1);
    assertThat(result.slug()).isEqualTo("recovery-bistro");
    assertOwnerCanSignIn(result);
  }

  @Test
  void timeoutAfterAnalyticsThenRetryKeepsOneOwner() {
    doAnswer(
            invocation -> {
              int n = analyticsCalls.incrementAndGet();
              if (n == 1) {
                throw new BusinessService.ManageException("The analytics service could not record the business.");
              }
              return null;
            })
        .when(analytics)
        .register(anyString(), anyString(), anyString(), anyString(), anyString());

    BusinessService.Draft draft = sampleDraft();
    try {
      businesses.create(draft);
    } catch (BusinessService.ManageException ignored) {
      // interrupted after content, during analytics
    }

    BusinessService.Result result = businesses.create(draft);
    assertThat(contentCreates.get()).isEqualTo(1);
    assertThat(jdbc.queryForObject("select count(*) from accounts where company_slug = ?", Integer.class, result.slug()))
        .isEqualTo(1);
    assertOwnerCanSignIn(result);
  }

  @Test
  void timeoutAfterOwnerWriteThenRetryReturnsSameUsableLogin() {
    BusinessService.Draft draft = sampleDraft();
    BusinessService.Result first = businesses.create(draft);
    assertThat(first.password()).isNotBlank();

    // Simulate lost response after owner row was written: request stays incomplete.
    jdbc.update("update create_requests set status = 'started' where request_key = ?", REQUEST_KEY);

    BusinessService.Result retried = businesses.create(draft);
    assertThat(contentCreates.get()).isEqualTo(1);
    assertThat(jdbc.queryForObject("select count(*) from accounts where email = ?", Integer.class, OWNER_EMAIL))
        .isEqualTo(1);
    assertThat(retried.password()).isEqualTo(first.password());
    assertOwnerCanSignIn(retried);
  }

  @Test
  void completedRequestReplaysWithoutSecondContentWrite() {
    BusinessService.Result first = businesses.create(sampleDraft());
    BusinessService.Result second = businesses.create(sampleDraft());
    assertThat(contentCreates.get()).isEqualTo(1);
    assertThat(second.slug()).isEqualTo(first.slug());
    assertThat(second.password()).isEqualTo(first.password());
    assertOwnerCanSignIn(second);
  }

  private CatalogClient.Created createOnce(BusinessService.Draft draft) {
    String key = draft.requestKey();
    if (key != null && byRequestKey.containsKey(key)) {
      return byRequestKey.get(key);
    }
    contentCreates.incrementAndGet();
    String slug = BusinessService.slugify(draft.name());
    CatalogClient.Created created =
        new CatalogClient.Created(slug, draft.name(), draft.kindId(), "Europe/Berlin", "de", "");
    bySlug.put(
        slug,
        new Company(
            companyIds.incrementAndGet(),
            created.slug(),
            created.name(),
            created.category(),
            created.timezone(),
            created.locale()));
    if (key != null && !key.isBlank()) {
      byRequestKey.put(key, created);
    }
    return created;
  }

  private void assertOwnerCanSignIn(BusinessService.Result result) {
    Account owner = accounts.findByEmail(OWNER_EMAIL).orElseThrow();
    assertThat(owner.companySlug()).isEqualTo(result.slug());
    assertThat(encoder.matches(result.password(), owner.passwordHash())).isTrue();
  }

  private static BusinessService.Draft sampleDraft() {
    return new BusinessService.Draft(
        "Recovery Bistro",
        "restaurant",
        "Gori",
        "Main 1",
        "+995 555 000 111",
        "A quiet place for guests after a long day out.",
        OWNER_EMAIL,
        REQUEST_KEY);
  }
}
