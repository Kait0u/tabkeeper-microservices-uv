package pl.kaitoudev.tabkeeper.shared.security;

import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Explicitly imported key configuration shared by the issuer and token verifiers. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtProperties.class)
public class JwtKeyConfig {
  /** JCA algorithm corresponding to HS256 JWT signatures. */
  private static final String SECRET_KEY_ALGORITHM = "HmacSHA256";

  /** Constructs the key from literal secret text without generating or decoding key material. */
  @Bean
  SecretKey jwtSecretKey(JwtProperties properties) {
    return new SecretKeySpec(
        properties.jwtSecret().getBytes(StandardCharsets.UTF_8), SECRET_KEY_ALGORITHM);
  }
}
