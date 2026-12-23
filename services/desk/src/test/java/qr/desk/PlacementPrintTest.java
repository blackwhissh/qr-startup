package qr.desk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** QR-37: downloaded SVG and PNG cards decode to this location's placement URLs. */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:desk-print;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "analytics.manage.email=operator@localhost",
      "analytics.manage.password=test-manage-password",
      "internal.token=test-internal-token",
      "content.base-url=http://127.0.0.1:9",
      "analytics.base-url=http://127.0.0.1:9"
    })
@AutoConfigureMockMvc
class PlacementPrintTest {
  private static final Pattern CSRF = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"");
  private static final Pattern RECT =
      Pattern.compile("<rect x=\"(\\d+)\" y=\"(\\d+)\" width=\"(\\d+)\" height=\"(\\d+)\" fill=\"#000\"/>");
  private static final String HOME = "alpha-bistro";
  private static final String OTHER = "beta-bakery";
  private static final String TABLE = "aabbccddeeff";
  private static final String BILL = "bbccddeeff00";
  private static final String FOREIGN = "ccddeeff0011";

  @Autowired private MockMvc mockMvc;
  @Autowired private AccountRepository accounts;
  @Autowired private ManageAuth auth;

  @MockitoBean private CatalogClient catalog;
  @MockitoBean private AnalyticsClient analytics;

  @BeforeEach
  void seed() {
    if (accounts.findOwner(HOME).isEmpty()) {
      accounts.insertOwner("alpha@example.test", auth.hash("alpha-password-1"), HOME, "Alpha Bistro");
    }
    when(catalog.findBySlug(anyString()))
        .thenAnswer(
            invocation -> {
              String slug = invocation.getArgument(0, String.class);
              if (HOME.equals(slug)) {
                return Optional.of(new Company(1, HOME, "Alpha Bistro", "restaurant", "Europe/Berlin", "de"));
              }
              if (OTHER.equals(slug)) {
                return Optional.of(new Company(2, OTHER, "Beta Bakery", "cafe", "Europe/Berlin", "de"));
              }
              return Optional.empty();
            });
    when(catalog.placements(HOME))
        .thenReturn(
            List.of(
                card(TABLE, "Table 1", "/?brand=alpha-bistro&entry=menu&placement=" + TABLE),
                card(BILL, "Bill", "/?brand=alpha-bistro&entry=review&placement=" + BILL)));
    when(catalog.placements(OTHER))
        .thenReturn(List.of(card(FOREIGN, "Other table", "/?brand=beta-bakery&entry=menu&placement=" + FOREIGN)));
  }

  @Test
  void downloadedCardsDecodeAndForeignSelectionsStayOut() throws Exception {
    MockHttpSession session = signIn();
    String tableUrl = "http://localhost/q/" + TABLE;
    String billUrl = "http://localhost/q/" + BILL;

    byte[] tablePng =
        mockMvc
            .perform(get("/manage/placements/" + TABLE + "/card.png").session(session).param("slug", HOME))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Disposition", "attachment; filename=\"" + TABLE + ".png\""))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    byte[] billSvg =
        mockMvc
            .perform(get("/manage/placements/" + BILL + "/card.svg").session(session).param("slug", HOME))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertEquals(tableUrl, decode(ImageIO.read(new ByteArrayInputStream(tablePng))));
    String svg = new String(billSvg, StandardCharsets.UTF_8);
    assertTrue(svg.contains(billUrl));
    assertEquals(billUrl, decode(raster(svg)));

    mockMvc
        .perform(get("/manage/placements/" + FOREIGN + "/card.png").session(session).param("slug", HOME))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(get("/manage/placements/print").session(session).param("slug", HOME).param("id", FOREIGN))
        .andExpect(status().isOk())
        .andExpect(
            result ->
                assertTrue(
                    result.getResponse().getContentAsString().contains("That print card is not part of this location.")));
    mockMvc
        .perform(get("/manage/placements/print").session(session).param("slug", OTHER))
        .andExpect(status().isForbidden());

    String sheet =
        mockMvc
            .perform(get("/manage/placements/print").session(session).param("slug", HOME))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertTrue(sheet.contains(tableUrl));
    assertTrue(sheet.contains(billUrl));
    assertTrue(!sheet.contains(FOREIGN));
  }

  private static CatalogClient.Placement card(String id, String label, String destination) {
    return new CatalogClient.Placement(id, HOME, HOME, "lunch", label, destination, false, 1);
  }

  private static String decode(BufferedImage image) throws Exception {
    BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)));
    return new MultiFormatReader().decode(bitmap).getText();
  }

  private static BufferedImage raster(String svg) {
    Matcher size = Pattern.compile("width=\"(\\d+)\" height=\"(\\d+)\"").matcher(svg);
    assertTrue(size.find());
    int width = Integer.parseInt(size.group(1));
    int height = Integer.parseInt(size.group(2));
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = image.createGraphics();
    graphics.setColor(Color.WHITE);
    graphics.fillRect(0, 0, width, height);
    graphics.setColor(Color.BLACK);
    Matcher rect = RECT.matcher(svg);
    while (rect.find()) {
      graphics.fillRect(
          Integer.parseInt(rect.group(1)),
          Integer.parseInt(rect.group(2)),
          Integer.parseInt(rect.group(3)),
          Integer.parseInt(rect.group(4)));
    }
    graphics.dispose();
    return image;
  }

  private MockHttpSession signIn() throws Exception {
    MvcResult loginPage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn();
    Matcher matcher = CSRF.matcher(loginPage.getResponse().getContentAsString());
    assertTrue(matcher.find());
    MockHttpSession preLogin = (MockHttpSession) loginPage.getRequest().getSession(true);
    MvcResult loggedIn =
        mockMvc
            .perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/manage/login")
                    .session(preLogin)
                    .param("csrf", matcher.group(1))
                    .param("email", "alpha@example.test")
                    .param("password", "alpha-password-1"))
            .andExpect(status().is3xxRedirection())
            .andReturn();
    return (MockHttpSession) loggedIn.getRequest().getSession();
  }
}
