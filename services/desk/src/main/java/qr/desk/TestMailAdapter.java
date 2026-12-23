package qr.desk;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** QR-34 test mail adapter. Messages stay in memory and are not sent to a provider. */
@Component
public class TestMailAdapter {
  private final List<Message> messages = new ArrayList<>();

  public synchronized void send(String to, String subject, String body) {
    messages.add(new Message(to, subject, body));
  }

  public synchronized List<Message> messages() {
    return List.copyOf(messages);
  }

  public synchronized Message lastTo(String email) {
    for (int i = messages.size() - 1; i >= 0; i--) {
      if (messages.get(i).to().equals(email)) return messages.get(i);
    }
    return null;
  }

  public record Message(String to, String subject, String body) {}
}
