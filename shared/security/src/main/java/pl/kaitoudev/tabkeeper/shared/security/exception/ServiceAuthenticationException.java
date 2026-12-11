package pl.kaitoudev.tabkeeper.shared.security.exception;

/**
 * Reports failure to obtain internal credentials without misidentifying the end user as invalid.
 */
public class ServiceAuthenticationException extends RuntimeException {
  /** Creates a generic internal authentication dependency failure. */
  public ServiceAuthenticationException() {
    super("Internal service authentication is unavailable.");
  }
}
