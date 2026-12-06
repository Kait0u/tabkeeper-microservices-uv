package pl.kaitoudev.tabkeeper.service.user.domain.model;

import java.time.Instant;

/**
 * Carries freshly issued credentials to the transport layer.
 *
 * @param accessToken signed user JWT
 * @param accessExpiresAt access expiry
 * @param refreshToken opaque single-use refresh credential
 * @param refreshExpiresAt absolute login-session expiry
 */
public record AuthTokens(
    String accessToken, Instant accessExpiresAt, String refreshToken, Instant refreshExpiresAt) {
  /** Redacts bearer credentials from incidental logging. */
  @Override
  public String toString() {
    return "AuthTokens[credentials=REDACTED]";
  }
}
