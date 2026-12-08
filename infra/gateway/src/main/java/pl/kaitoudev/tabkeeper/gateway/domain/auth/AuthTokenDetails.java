package pl.kaitoudev.tabkeeper.gateway.domain.auth;

import java.time.Instant;

/**
 * Carries issued credentials from the Auth gRPC client to the gateway's HTTP layer.
 *
 * @param accessToken signed access JWT
 * @param tokenType authorization scheme reported by Auth Service
 * @param accessExpiresAt access-token expiry
 * @param refreshToken opaque single-use refresh credential
 * @param refreshExpiresAt absolute login-session expiry
 */
public record AuthTokenDetails(
    String accessToken,
    String tokenType,
    Instant accessExpiresAt,
    String refreshToken,
    Instant refreshExpiresAt) {

  /** Prevents accidental credential disclosure through diagnostic logging. */
  @Override
  public String toString() {
    return "AuthTokenDetails[credentials=REDACTED]";
  }
}
