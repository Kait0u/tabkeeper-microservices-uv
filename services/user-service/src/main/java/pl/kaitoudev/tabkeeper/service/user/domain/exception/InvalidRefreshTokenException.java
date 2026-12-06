package pl.kaitoudev.tabkeeper.service.user.domain.exception;

/** Rejects an unknown, expired, revoked, or reused refresh credential without disclosing which. */
public class InvalidRefreshTokenException extends RuntimeException {
  /** Constructs a generic refresh authentication error. */
  public InvalidRefreshTokenException() {
    super("Invalid refresh token.");
  }
}
