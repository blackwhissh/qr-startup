package qr.desk;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** QR-89: discovery lists only opted-in public names, and opting out removes the venue. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-network;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
class NetworkTest {
  @Autowired private NetworkStore network;

  @Test
  void discoveryShowsOnlyOptedInPublicNames() {
    network.save("hidden-cafe", "Hidden Cafe", false, false);
    network.loadSample("shown-cafe", "Shown Cafe");
    network.loadSample("shown-cafe", "Shown Cafe");

    assertThat(network.discover()).extracting(NetworkStore.Listing::slug).containsExactly("shown-cafe");
    assertThat(network.discover().getFirst().publicName()).isEqualTo("Shown Cafe");
    assertThat(network.current("hidden-cafe").optedIn()).isFalse();

    network.save("shown-cafe", "Shown Cafe", false, true);
    assertThat(network.discover()).isEmpty();
  }
}
