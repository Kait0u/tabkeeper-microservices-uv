package pl.kaitoudev.tabkeeper.service.user.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configures User Service's token issuance and absolute session lifetimes.
 *
 * @param accessTokenLifetime lifetime of a user access token
 * @param refreshTokenLifetime absolute lifetime of a login session
 */
@ConfigurationProperties("auth")
public record AuthProperties(Duration accessTokenLifetime, Duration refreshTokenLifetime) {

  /** Rejects incomplete or unsafe token configuration during application startup. */
  public AuthProperties {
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
}
