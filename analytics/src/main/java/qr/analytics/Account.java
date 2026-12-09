package qr.analytics;

public record Account(
    long id,
    String email,
    String passwordHash,
    String role,
    Long companyId,
    String companySlug,
    String companyName) {

  public boolean operator() {
    return "operator".equals(role);
  }
}
