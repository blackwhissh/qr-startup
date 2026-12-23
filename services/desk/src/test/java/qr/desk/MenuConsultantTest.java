package qr.desk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MenuConsultantTest {
  @Test
  void sparseSampleAbstainsAndAReadySampleCitesMetricsWithoutPublishing() {
    BrandProfile menu =
        new BrandProfile(
            "Cafe",
            "",
            "",
            "",
            "",
            "",
            "",
            "",
            List.of(),
            List.of(),
            List.of(
                new BrandProfile.MenuGroup(
                    "food",
                    "Food",
                    "",
                    List.of(
                        new BrandProfile.Dish("soup", "Soup", "", "7"),
                        new BrandProfile.Dish("bread", "Bread", "", "3")))),
            List.of(),
            List.of(),
            1L);
    MenuConsultant.Draft sparse =
        MenuConsultant.draft(Map.of("sparse", true, "qualifiedActions", 4, "itemOpenTotal", 4), menu);
    assertTrue(sparse.abstain());
    assertTrue(sparse.suggestions().isEmpty());

    MenuConsultant.Draft ready =
        MenuConsultant.draft(
            Map.of(
                "sparse",
                false,
                "qualifiedActions",
                40,
                "itemOpenTotal",
                24,
                "itemOpens",
                List.of(Map.of("itemId", "soup", "opens", 24))),
            menu);
    assertFalse(ready.abstain());
    assertEquals(2, ready.suggestions().size());
    for (MenuConsultant.Suggestion suggestion : ready.suggestions()) {
      assertTrue(suggestion.metric().contains("item opens"), suggestion.metric());
      assertFalse(suggestion.text().toLowerCase().contains("publish"));
    }
    assertTrue(ready.suggestions().get(0).metric().contains("bread"));
    assertTrue(ready.suggestions().get(1).metric().contains("soup"));
  }
}
