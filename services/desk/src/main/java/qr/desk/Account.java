package qr.desk;

public record Account(
    long id,
    String email,
    String passwordHash,
    String role,
    Long companyId,
    String companySlug,
    String companyName,
    int sessionVersion) {

  public boolean operator() {
    return "operator".equals(role);
  }
}
