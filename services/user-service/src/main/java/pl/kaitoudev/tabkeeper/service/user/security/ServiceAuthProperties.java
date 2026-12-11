package pl.kaitoudev.tabkeeper.service.user.security;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configures machine identities without storing their plaintext secrets.
 *
 * @param tokenLifetime short-lived service token lifetime
 * @param clientSecretHashes service ID to SHA-256 hexadecimal credential digest
 */
@ConfigurationProperties("auth.service")
public record ServiceAuthProperties(
    Duration tokenLifetime, Map<String, String> clientSecretHashes) {
  /** Validates configured digests; a blank digest disables that machine login. */
  public ServiceAuthProperties {
    if (tokenLifetime == null
        || tokenLifetime.isNegative()
        || tokenLifetime.isZero()
        || tokenLifetime.getNano() != 0) {
      throw new IllegalArgumentException("Service token lifetime must be positive whole seconds.");
    }

    clientSecretHashes = clientSecretHashes == null ? Map.of() : Map.copyOf(clientSecretHashes);
    for (String hash : clientSecretHashes.values()) {
      if (!hash.isBlank() && !hash.matches("[0-9a-fA-F]{64}")) {
        throw new IllegalArgumentException("Machine credential digests must be SHA-256 hex.");
      }
    }
  }

  /** Keeps credential digests out of incidental diagnostics. */
  @Override
  public String toString() {
    return "ServiceAuthProperties[credentials=REDACTED]";
  }
}
