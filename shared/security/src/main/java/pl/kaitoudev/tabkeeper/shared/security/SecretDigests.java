package pl.kaitoudev.tabkeeper.shared.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Hashes high-entropy machine/refresh credentials, not human passwords. */
public final class SecretDigests {
  /** JVM-required digest algorithm. */
  private static final String ALGORITHM = "SHA-256";

  /** Prevents construction of this utility. */
  private SecretDigests() {}

  /** Returns a hexadecimal SHA-256 digest without retaining the supplied plaintext. */
  public static String sha256Hex(String secret) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance(ALGORITHM).digest(secret.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("The JVM must support SHA-256.", exception);
    }
  }

  /** Compares a configured digest against a high-entropy presented credential in constant time. */
  public static boolean matches(String secret, String expectedHexDigest) {
    if (expectedHexDigest == null || expectedHexDigest.isBlank()) {
      return false;
    }

    return MessageDigest.isEqual(
        HexFormat.of().parseHex(expectedHexDigest), HexFormat.of().parseHex(sha256Hex(secret)));
  }
}
