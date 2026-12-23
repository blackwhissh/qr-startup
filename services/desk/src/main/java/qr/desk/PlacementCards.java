package qr.desk;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import javax.imageio.ImageIO;

final class PlacementCards {
  static final int QUIET_ZONE = 4;
  private static final int CELL = 8;

  private PlacementCards() {}

  static BitMatrix matrix(String url) {
    try {
      return new QRCodeWriter()
          .encode(
              url,
              BarcodeFormat.QR_CODE,
              0,
              0,
              Map.of(
                  EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.Q,
                  EncodeHintType.MARGIN, QUIET_ZONE,
                  EncodeHintType.CHARACTER_SET, "UTF-8"));
    } catch (WriterException error) {
      throw new BusinessService.ManageException("The print card could not be drawn.");
    }
  }

  static byte[] png(String url) {
    BitMatrix matrix = matrix(url);
    int scale = CELL;
    int width = matrix.getWidth() * scale;
    int height = matrix.getHeight() * scale;
    BufferedImage image = new BufferedImage(width, height + 36, BufferedImage.TYPE_INT_RGB);
    for (int y = 0; y < height + 36; y++) {
      for (int x = 0; x < width; x++) image.setRGB(x, y, 0xFFFFFF);
    }
    for (int y = 0; y < matrix.getHeight(); y++) {
      for (int x = 0; x < matrix.getWidth(); x++) {
        if (!matrix.get(x, y)) continue;
        for (int dy = 0; dy < scale; dy++) {
          for (int dx = 0; dx < scale; dx++) image.setRGB(x * scale + dx, y * scale + dy, 0x000000);
        }
      }
    }
    Graphics2D graphics = image.createGraphics();
    graphics.setColor(Color.BLACK);
    graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
    graphics.drawString(url, 8, height + 24);
    graphics.dispose();
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      ImageIO.write(image, "png", out);
      return out.toByteArray();
    } catch (IOException error) {
      throw new BusinessService.ManageException("The print card could not be drawn.");
    }
  }

  static byte[] svg(String url, String label) {
    BitMatrix matrix = matrix(url);
    int scale = CELL;
    int width = matrix.getWidth() * scale;
    int height = matrix.getHeight() * scale;
    StringBuilder svg = new StringBuilder();
    svg.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"")
        .append(width)
        .append("\" height=\"")
        .append(height + 48)
        .append("\" viewBox=\"0 0 ")
        .append(width)
        .append(" ")
        .append(height + 48)
        .append("\">");
    svg.append("<rect width=\"100%\" height=\"100%\" fill=\"#fff\"/>");
    for (int y = 0; y < matrix.getHeight(); y++) {
      for (int x = 0; x < matrix.getWidth(); x++) {
        if (!matrix.get(x, y)) continue;
        svg.append("<rect x=\"")
            .append(x * scale)
            .append("\" y=\"")
            .append(y * scale)
            .append("\" width=\"")
            .append(scale)
            .append("\" height=\"")
            .append(scale)
            .append("\" fill=\"#000\"/>");
      }
    }
    svg.append("<text x=\"8\" y=\"")
        .append(height + 22)
        .append("\" font-family=\"sans-serif\" font-size=\"14\" fill=\"#111\">")
        .append(escape(label))
        .append("</text>");
    svg.append("<text x=\"8\" y=\"")
        .append(height + 40)
        .append("\" font-family=\"sans-serif\" font-size=\"12\" fill=\"#111\">")
        .append(escape(url))
        .append("</text></svg>");
    return svg.toString().getBytes(StandardCharsets.UTF_8);
  }

  private static String escape(String value) {
    if (value == null) return "";
    return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }
}
