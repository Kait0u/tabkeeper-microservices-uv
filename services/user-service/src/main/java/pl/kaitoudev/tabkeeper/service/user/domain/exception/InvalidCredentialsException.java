package pl.kaitoudev.tabkeeper.service.user.domain.exception;

/** Hides whether login failed because of account existence, password, or account state. */
public class InvalidCredentialsException extends RuntimeException {
  /** Constructs the same public error for all invalid login attempts. */
  public InvalidCredentialsException() {
    super("Invalid email or password.");
  }
}
