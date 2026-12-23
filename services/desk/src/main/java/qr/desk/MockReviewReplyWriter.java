package qr.desk;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** In-memory provider. It never calls a live review network. */
@Component
public class MockReviewReplyWriter implements ReviewReplyWriter {
  public record Sent(String slug, String reviewId, String body) {}

  private final List<Sent> sent = new ArrayList<>();

  @Override
  public synchronized void write(String slug, String reviewId, String body) {
    sent.add(new Sent(slug, reviewId, body));
  }

  public synchronized List<Sent> sent() {
    return List.copyOf(sent);
  }
}
