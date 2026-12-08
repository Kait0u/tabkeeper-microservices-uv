package pl.kaitoudev.tabkeeper.shared.security.exception;

/** Rejects an authenticated caller that does not own the requested operation or resource. */
public class ForbiddenOperationException extends RuntimeException {
  /** Creates a permission failure without exposing resource or credential details. */
  public ForbiddenOperationException() {
    super("Access denied.");
  }
}
