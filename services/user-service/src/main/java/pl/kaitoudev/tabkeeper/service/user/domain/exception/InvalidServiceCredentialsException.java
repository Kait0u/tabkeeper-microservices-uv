package pl.kaitoudev.tabkeeper.service.user.domain.exception;

/** Rejects an unknown or incorrectly authenticated machine without disclosing registry contents. */
public class InvalidServiceCredentialsException extends RuntimeException {
  /** Creates a uniform machine-authentication failure. */
  public InvalidServiceCredentialsException() {
    super("Invalid service credentials.");
  }
}
