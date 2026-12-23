package qr.desk;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Order(1)
public class ManageAuth implements ApplicationRunner {
  static final String ACCOUNT = "accountId";
  static final String SESSION_VERSION = "sessionVersion";
  static final String CSRF = "csrf";

  private static final char[] PASSWORD_ALPHABET =
      "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789".toCharArray();
  private static final int LOCK_LIMIT = 8;
  private static final long LOCK_WINDOW_MS = 15 * 60_000L;

  private final AccountRepository accounts;
  private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
  private final String dummyHash = encoder.encode("not-a-real-password");
  private final SecureRandom random = new SecureRandom();
  private final Map<String, ArrayDeque<Long>> failures = new ConcurrentHashMap<>();
  private final String operatorEmail;
  private final String operatorPassword;

  public ManageAuth(
      AccountRepository accounts,
      @Value("${analytics.manage.email}") String operatorEmail,
      @Value("${analytics.manage.password:}") String operatorPassword) {
    this.accounts = accounts;
    this.operatorEmail = operatorEmail.trim().toLowerCase(Locale.ROOT);
    this.operatorPassword = operatorPassword == null ? "" : operatorPassword;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (operatorPassword.isBlank()) {
      throw new IllegalStateException("Set MANAGE_PASSWORD before starting management");
    }
    accounts.saveOperator(operatorEmail, encoder.encode(operatorPassword));
  }

  public Account current(HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    if (session == null) return null;
    Object id = session.getAttribute(ACCOUNT);
    if (!(id instanceof Long accountId)) return null;
    Account account = accounts.findById(accountId).orElse(null);
    if (account == null || accounts.closed(account.id())) return null;
    Object version = session.getAttribute(SESSION_VERSION);
    if (!(version instanceof Integer stored) || stored != account.sessionVersion()) return null;
    return account;
  }

  public String csrf(HttpServletRequest request) {
    HttpSession session = request.getSession(true);
    Object existing = session.getAttribute(CSRF);
    if (existing instanceof String token && !token.isBlank()) return token;
    String token = token();
    session.setAttribute(CSRF, token);
    return token;
  }

  public boolean csrfOk(HttpServletRequest request) {
    if (!sameOrigin(request)) return false;
    HttpSession session = request.getSession(false);
    if (session == null) return false;
    Object expected = session.getAttribute(CSRF);
    String given = request.getParameter("csrf");
    if (!(expected instanceof String token) || given == null) return false;
    return MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * Reject cross-site mutations. Browsers send Origin (or Referer) on foreign-origin POSTs;
   * a matching same-site request is allowed. Missing both headers still relies on the CSRF
   * token for HTML forms.
   */
  public boolean sameOrigin(HttpServletRequest request) {
    String expected = expectedOrigin(request);
    String origin = header(request, "Origin");
    if (!origin.isEmpty() && !"null".equalsIgnoreCase(origin)) {
      return originEquals(expected, origin);
    }
    String referer = header(request, "Referer");
    if (!referer.isEmpty()) {
      return referer.startsWith(expected + "/") || referer.equals(expected);
    }
    return true;
  }

  static String expectedOrigin(HttpServletRequest request) {
    String remote = request.getRemoteAddr();
    boolean loopback =
        "127.0.0.1".equals(remote) || "::1".equals(remote) || "0:0:0:0:0:0:0:1".equals(remote);
    String proto = loopback ? header(request, "X-Forwarded-Proto") : "";
    String host = loopback ? header(request, "X-Forwarded-Host") : "";
    if (!proto.equals("https") && !proto.equals("http")) {
      proto = request.getScheme() == null ? "http" : request.getScheme().toLowerCase(Locale.ROOT);
    }
    if (!host.matches("[a-z0-9.:\\-]{1,200}")) {
      host = request.getHeader("Host");
      host = host == null ? "" : host.trim().toLowerCase(Locale.ROOT);
    }
    if (host.isBlank()) host = "localhost";
    return proto + "://" + host;
  }

  private static boolean originEquals(String expected, String origin) {
    String normalized = origin.trim().toLowerCase(Locale.ROOT);
    while (normalized.endsWith("/")) normalized = normalized.substring(0, normalized.length() - 1);
    return expected.equals(normalized);
  }

  private static String header(HttpServletRequest request, String name) {
    String value = request.getHeader(name);
    return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
  }

  public String login(HttpServletRequest request, String email, String password) {
    String client = client(request);
    if (locked(client)) return "Too many attempts. Wait a few minutes.";
    String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    Account account = accounts.findByEmail(normalized).orElse(null);
    String hash = account == null ? dummyHash : account.passwordHash();
    boolean match = encoder.matches(password == null ? "" : password, hash);
    if (account == null || !match || !accounts.verified(account.id()) || accounts.closed(account.id())) {
      recordFailure(client);
      return "Email or password is wrong.";
    }
    HttpSession previous = request.getSession(false);
    if (previous != null) previous.invalidate();
    HttpSession session = request.getSession(true);
    session.setAttribute(ACCOUNT, account.id());
    session.setAttribute(SESSION_VERSION, account.sessionVersion());
    session.setAttribute(CSRF, token());
    failures.remove(client);
    return "";
  }

  public void logout(HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    if (session != null) session.invalidate();
  }

  public String hash(String password) {
    return encoder.encode(password);
  }

  public String randomPassword() {
    char[] chars = new char[14];
    for (int i = 0; i < chars.length; i++) chars[i] = PASSWORD_ALPHABET[random.nextInt(PASSWORD_ALPHABET.length)];
    return new String(chars);
  }

  private String token() {
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    StringBuilder out = new StringBuilder(bytes.length * 2);
    for (byte value : bytes) out.append(String.format("%02x", value));
    return out.toString();
  }

  private boolean locked(String client) {
    long now = System.currentTimeMillis();
    ArrayDeque<Long> recent = failures.computeIfAbsent(client, key -> new ArrayDeque<>());
    synchronized (recent) {
      while (!recent.isEmpty() && now - recent.peekFirst() > LOCK_WINDOW_MS) recent.removeFirst();
      return recent.size() >= LOCK_LIMIT;
    }
  }

  private void recordFailure(String client) {
    long now = System.currentTimeMillis();
    ArrayDeque<Long> recent = failures.computeIfAbsent(client, key -> new ArrayDeque<>());
    synchronized (recent) {
      while (!recent.isEmpty() && now - recent.peekFirst() > LOCK_WINDOW_MS) recent.removeFirst();
      recent.addLast(now);
    }
  }

  private static String client(HttpServletRequest request) {
    String remote = request.getRemoteAddr();
    boolean loopback = "127.0.0.1".equals(remote) || "::1".equals(remote) || "0:0:0:0:0:0:0:1".equals(remote);
    if (loopback) {
      String forwarded = request.getHeader("CF-Connecting-IP");
      if (forwarded != null && forwarded.matches("[0-9a-fA-F:.]{3,45}")) return forwarded;
    }
    return remote == null ? "unknown" : remote;
  }
}
