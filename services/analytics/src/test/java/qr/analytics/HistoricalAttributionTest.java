package qr.analytics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** QR-36: earlier events keep the placement snapshot; a repeated request counts once. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:analytics-history;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class HistoricalAttributionTest {
  @Autowired private MockMvc mockMvc;
  @Autowired private EventStore events;
  @Autowired private CompanyRepository companies;

  @MockitoBean private PlacementLookup placements;

  @Test
  void reassignmentLeavesEarlierEventsAndDuplicateRequestsCountOnce() throws Exception {
    when(placements.find("cafe", "aabbccddeeff"))
        .thenReturn(
            new PlacementLookup.Snapshot("known", 1, "Table 1", "lunch", "/?brand=cafe&entry=menu&placement=aabbccddeeff"),
            new PlacementLookup.Snapshot("known", 1, "Table 1", "lunch", "/?brand=cafe&entry=menu&placement=aabbccddeeff"),
            new PlacementLookup.Snapshot("known", 2, "Bill", "dinner", "/?brand=cafe&entry=review&placement=aabbccddeeff"));
    when(placements.find("cafe", "ffffffffffff"))
        .thenReturn(PlacementLookup.Snapshot.unknown("ffffffffffff"));
    when(placements.find("cafe", "")).thenReturn(PlacementLookup.Snapshot.legacy());

    postScan("aabbccddeeff", "request-one-aaaa");
    postScan("aabbccddeeff", "request-one-aaaa");
    postScan("aabbccddeeff", "request-two-bbbb");
    postScan("ffffffffffff", "request-unknown-1");
    postScan("", "request-legacy-01");

    Company cafe = companies.findBySlug("cafe").orElseThrow();
    List<EventStore.StoredPlacement> rows = events.placements(cafe.id());
    assertEquals(4, rows.size());
    assertEquals("Table 1", rows.get(0).label());
    assertEquals(1, rows.get(0).revision());
    assertEquals("/?brand=cafe&entry=menu&placement=aabbccddeeff", rows.get(0).destination());
    assertEquals("Bill", rows.get(1).label());
    assertEquals(2, rows.get(1).revision());
    assertEquals("unknown", rows.get(2).state());
    assertEquals("legacy", rows.get(3).state());
  }

  private void postScan(String placementId, String requestId) throws Exception {
    mockMvc
        .perform(
            post("/api/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"brand":"cafe","entry":"menu","kind":"scan","target":"","lang":"de","device":"phone","visitor":"visitor-hist-1","placementId":"%s","requestId":"%s"}
                    """
                        .formatted(placementId, requestId)))
        .andExpect(status().isNoContent());
  }
}
