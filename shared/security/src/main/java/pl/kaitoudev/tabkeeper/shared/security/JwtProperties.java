package pl.kaitoudev.tabkeeper.shared.security;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Defines the JWT settings shared by token issuance and verification.
 *
 * @param issuer trusted token issuer
 * @param audience intended application audience
 * @param jwtSecret literal UTF-8 shared secret, not Base64-decoded
 */
@ConfigurationProperties("auth")
public record JwtProperties(String issuer, String audience, String jwtSecret) {
  /** Minimum HS256 key size; deployment secrets must also be cryptographically random. */
  private static final int MINIMUM_SECRET_BYTES = 32;

  /** Rejects incomplete or undersized configuration at application startup. */
  public JwtProperties {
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
  }

  /** Keeps bearer-signing material out of incidental diagnostics. */
  @Override
  public String toString() {
    return "JwtProperties[jwtSecret=REDACTED]";
  }
}
