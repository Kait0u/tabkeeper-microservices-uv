package pl.kaitoudev.tabkeeper.gateway.dto.auth;

import java.time.Instant;
import lombok.Builder;

/**
 * Exposes the Auth Service's token response using the gateway's camelCase JSON convention.
 *
 * @param accessToken signed access JWT
 * @param tokenType authorization scheme
 * @param accessExpiresAt access-token expiry
 * @param refreshToken replacement refresh credential
 * @param refreshExpiresAt absolute login-session expiry
 */
@Builder
public record AuthTokenResponse(
    String accessToken,
    String tokenType,
    Instant accessExpiresAt,
    String refreshToken,
    Instant refreshExpiresAt) {

  /** Prevents accidental credential disclosure through diagnostic logging. */
  @Override
  public String toString() {
    return "AuthTokenResponse[credentials=REDACTED]";
  }
}
