package qr.desk;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** QR-34: verification and reset tokens. Responses do not say whether an address can sign in. */
@Service
public class RecoveryService {
  static final String GENERIC = "If that address can sign in, a link is on its way.";
  private static final long TTL_MS = 60 * 60_000L;

  private final JdbcTemplate jdbc;
  private final AccountRepository accounts;
  private final ManageAuth auth;
  private final TestMailAdapter mail;
  private final SecureRandom random = new SecureRandom();

  public RecoveryService(JdbcTemplate jdbc, AccountRepository accounts, ManageAuth auth, TestMailAdapter mail) {
    this.jdbc = jdbc;
    this.accounts = accounts;
    this.auth = auth;
    this.mail = mail;
  }

  public String requestReset(String email) {
    return requestReset(email, "en");
  }

  public String requestReset(String email, String lang) {
    String chosen = UiCatalog.lang(lang);
    issue(
        email,
        "reset",
        UiCatalog.text(chosen, "mail.reset.subject"),
        UiCatalog.text(chosen, "mail.reset.body") + "/manage/reset?token=");
    return GENERIC;
  }

  public String requestVerify(String email) {
    return requestVerify(email, "en");
  }

  public String requestVerify(String email, String lang) {
    String chosen = UiCatalog.lang(lang);
    issue(
        email,
        "verify",
        UiCatalog.text(chosen, "mail.verify.subject"),
        UiCatalog.text(chosen, "mail.verify.body") + "/manage/verify?lang=" + chosen + "&token=");
    return GENERIC;
  }

  public void verify(String token) {
    Token row = open(token, "verify");
    accounts.markVerified(row.accountId());
    consume(row.id());
  }

  public void reset(String token, String password) {
    if (password == null || password.length() < 10) {
      throw new BusinessService.ManageException("Use a password of at least 10 characters.");
    }
    Token row = open(token, "reset");
    accounts.updatePassword(row.accountId(), auth.hash(password));
    accounts.bumpSession(row.accountId());
    accounts.markVerified(row.accountId());
    consume(row.id());
  }

  public void peek(String token, String purpose) {
    open(token, purpose);
  }

  private void issue(String email, String purpose, String subject, String path) {
    String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    Account account = accounts.findByEmail(normalized).orElse(null);
    if (account == null) return;
    byte[] bytes = new byte[24];
    random.nextBytes(bytes);
    String token = HexFormat.of().formatHex(bytes);
    jdbc.update(
        """
        insert into account_tokens (token_hash, account_id, purpose, expires_at, used_at)
        values (?, ?, ?, ?, null)
        """,
        hash(token),
        account.id(),
        purpose,
        System.currentTimeMillis() + TTL_MS);
    mail.send(account.email(), subject, path + token);
  }

  private Token open(String token, String purpose) {
    if (token == null || !token.matches("[0-9a-f]{48}")) {
      throw new BusinessService.ManageException("This link is not valid.");
    }
    List<Token> rows =
        jdbc.query(
            """
            select id, account_id, purpose, expires_at, used_at
            from account_tokens where token_hash = ?
            """,
            (rs, row) ->
                new Token(
                    rs.getLong("id"),
                    rs.getLong("account_id"),
                    rs.getString("purpose"),
                    rs.getLong("expires_at"),
                    rs.getObject("used_at") == null ? null : rs.getLong("used_at")),
            hash(token));
    if (rows.isEmpty()) throw new BusinessService.ManageException("This link is not valid.");
    Token row = rows.get(0);
    if (!purpose.equals(row.purpose()) || row.usedAt() != null || row.expiresAt() < System.currentTimeMillis()) {
      throw new BusinessService.ManageException("This link is not valid.");
    }
    return row;
  }

  private void consume(long id) {
    jdbc.update("update account_tokens set used_at = ? where id = ?", System.currentTimeMillis(), id);
  }

  static String hash(String token) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (Exception error) {
      throw new IllegalStateException(error);
    }
  }

  private record Token(long id, long accountId, String purpose, long expiresAt, Long usedAt) {}
}
