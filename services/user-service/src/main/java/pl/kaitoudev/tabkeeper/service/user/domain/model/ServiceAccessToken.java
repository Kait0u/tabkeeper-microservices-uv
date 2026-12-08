package pl.kaitoudev.tabkeeper.service.user.domain.model;

import java.time.Instant;

/** Carries a newly issued machine access token and its expiry, without a refresh session. */
public record ServiceAccessToken(String accessToken, Instant expiresAt) {
  /** Redacts credentials from diagnostics. */
  @Override
  public String toString() {
    return "ServiceAccessToken[credentials=REDACTED]";
  }
}
