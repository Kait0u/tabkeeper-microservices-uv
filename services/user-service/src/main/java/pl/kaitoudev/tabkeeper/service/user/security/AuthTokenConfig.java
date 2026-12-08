package pl.kaitoudev.tabkeeper.service.user.security;

import java.time.Clock;
import javax.crypto.SecretKey;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import pl.kaitoudev.tabkeeper.shared.security.JwtKeyConfig;

/** Provides library-backed HS256 signing using one externally configured shared secret. */
@Configuration
@EnableConfigurationProperties({AuthProperties.class, ServiceAuthProperties.class})
@Import(JwtKeyConfig.class)
public class AuthTokenConfig {
  /** Supplies a replaceable UTC clock for token/session expiry. */
  @Bean
  Clock authClock() {
    return Clock.systemUTC();
  }

  /** Uses the literal secret bytes with Spring Security's HS256 encoder. */
  @Bean
  JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
    return NimbusJwtEncoder.withSecretKey(jwtSecretKey).algorithm(MacAlgorithm.HS256).build();
  }
}
