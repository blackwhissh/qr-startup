package qr.content;

/** Raised when a profile save races another editor (stale revision). */
public class ConflictException extends BusinessService.ManageException {
  public ConflictException(String message) {
    super(message);
  }
}
