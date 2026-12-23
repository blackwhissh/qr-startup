package qr.desk;

/** Mocked provider write for QR-85. Tests count how often a reply is sent. */
public interface ReviewReplyWriter {
  void write(String slug, String reviewId, String body);
}
