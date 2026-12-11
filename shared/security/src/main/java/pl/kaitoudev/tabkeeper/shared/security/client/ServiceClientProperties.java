package pl.kaitoudev.tabkeeper.shared.security.client;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configures one machine's credentials and token renewal margin.
 *
 * @param id receiver-known machine identity
 * @param secret externally supplied plaintext machine secret
 * @param renewalMargin time before expiry at which renewal is attempted
 */
@ConfigurationProperties("auth.client")
public record ServiceClientProperties(String id, String secret, Duration renewalMargin) {
  /** Validates identity and timing; blank secrets cannot authenticate but permit isolated tests. */
  public ServiceClientProperties {
    if (id == null || id.isBlank() || renewalMargin == null || renewalMargin.isNegative()) {
      throw new IllegalArgumentException(
          "Service client ID and nonnegative renewal margin are required.");
    }
  }

  /** Redacts machine credentials from incidental diagnostics. */
  @Override
  public String toString() {
    return "ServiceClientProperties[credentials=REDACTED]";
  }
}
