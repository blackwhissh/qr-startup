package qr.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ImageStoreTest {
  @TempDir Path temp;

  @Test
  void rejectsOversizedActiveMislabeledAndForeignFiles() throws Exception {
    ImageStore store = new ImageStore(temp.toString());
    byte[] jpeg = jpeg();
    assertThatThrownBy(() -> store.save("cafe", "big.jpg", "image/jpeg", "Zu groß", new byte[ImageStore.MAX_BYTES + 1]))
        .hasMessageContaining("too large");
    assertThatThrownBy(
            () ->
                store.save(
                    "cafe",
                    "active.jpg",
                    "image/jpeg",
                    "Aktiv",
                    "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>"
                        .getBytes(StandardCharsets.UTF_8)))
        .hasMessageContaining("not a photo");
    assertThatThrownBy(() -> store.save("cafe", "photo.jpg", "image/jpeg", "Falsch", png()))
        .hasMessageContaining("not the type");
    ImageStore.Stored saved = store.save("cafe", "room.jpg", "image/jpeg", "Gastraum", jpeg);
    assertThat(store.find("hafen-cafe", saved.id())).isNull();
    assertThat(store.bytes("hafen-cafe", saved.id())).isNull();
  }

  @Test
  void safePhotoSurvivesRedeployWithAlternativeText() throws Exception {
    ImageStore first = new ImageStore(temp.toString());
    ImageStore.Stored saved = first.save("cafe", "room.png", "image/png", "Gastraum mit Tischen", png());
    ImageStore again = new ImageStore(temp.toString());
    ImageStore.Stored found = again.find("cafe", saved.id());
    assertThat(found.alt()).isEqualTo("Gastraum mit Tischen");
    assertThat(again.bytes("cafe", saved.id())).isNotEmpty();
    assertThat(again.bytes("cafe", saved.id())[0] & 0xFF).isEqualTo(0xFF);
  }

  private static byte[] jpeg() throws Exception {
    return write("jpg");
  }

  private static byte[] png() throws Exception {
    return write("png");
  }

  private static byte[] write(String format) throws Exception {
    BufferedImage image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, format, out);
    return out.toByteArray();
  }
}
