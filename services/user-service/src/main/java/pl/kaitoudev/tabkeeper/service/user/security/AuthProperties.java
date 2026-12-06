package pl.kaitoudev.tabkeeper.service.user.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configures token identity, lifetimes, and an externally supplied HS256 secret.
 *
 * @param issuer trusted token issuer
 * @param audience intended application audience
 * @param accessTokenLifetime lifetime of a user access token
 * @param refreshTokenLifetime absolute lifetime of a login session
 * @param jwtSecret literal UTF-8 shared signing secret, not Base64-decoded
 */
@ConfigurationProperties("auth")
public record AuthProperties(
    String issuer,
    String audience,
    Duration accessTokenLifetime,
    Duration refreshTokenLifetime,
    String jwtSecret) {

  /** Minimum key length for HS256; operators must also ensure cryptographic randomness. */
  private static final int MINIMUM_SECRET_BYTES = 32;

  /** Rejects incomplete or unsafe token configuration during application startup. */
  public AuthProperties {
    if (issuer == null
        || issuer.isBlank()
        || audience == null
        || audience.isBlank()
        || jwtSecret == null
        || jwtSecret.isBlank()) {
      throw new IllegalArgumentException("Auth issuer, audience and JWT secret are required.");
    }
    if (jwtSecret.getBytes(StandardCharsets.UTF_8).length < MINIMUM_SECRET_BYTES) {
      throw new IllegalArgumentException("Auth JWT secret must contain at least 32 UTF-8 bytes.");
    }
    if (accessTokenLifetime == null
        || accessTokenLifetime.isNegative()
        || accessTokenLifetime.isZero()
        || accessTokenLifetime.getNano() != 0
        || refreshTokenLifetime == null
        || refreshTokenLifetime.isNegative()
        || refreshTokenLifetime.isZero()
        || refreshTokenLifetime.getNano() != 0
        || accessTokenLifetime.compareTo(refreshTokenLifetime) >= 0) {
      throw new IllegalArgumentException(
          "Auth lifetimes must be positive whole seconds; access lifetime must be shorter than refresh lifetime.");
    }
  }

  /** Prevents accidental disclosure of the signing secret in diagnostics. */
  @Override
  public String toString() {
    return "AuthProperties[jwtSecret=REDACTED]";
  }
}
