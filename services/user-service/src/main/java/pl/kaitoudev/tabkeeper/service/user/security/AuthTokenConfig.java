package pl.kaitoudev.tabkeeper.service.user.security;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Provides library-backed HS256 signing using one externally configured shared secret. */
@Configuration
@EnableConfigurationProperties(AuthProperties.class)
public class AuthTokenConfig {
  /** JCA algorithm corresponding to JWT HS256 signing. */
  private static final String SECRET_KEY_ALGORITHM = "HmacSHA256";

  /** Supplies a replaceable UTC clock for token/session expiry. */
  @Bean
  Clock authClock() {
    return Clock.systemUTC();
  }

  /** Uses the literal secret bytes with Spring Security's HS256 encoder. */
  @Bean
  JwtEncoder jwtEncoder(AuthProperties properties) {
    SecretKey secretKey =
        new SecretKeySpec(
            properties.jwtSecret().getBytes(StandardCharsets.UTF_8), SECRET_KEY_ALGORITHM);

    return NimbusJwtEncoder.withSecretKey(secretKey).algorithm(MacAlgorithm.HS256).build();
  }
}
