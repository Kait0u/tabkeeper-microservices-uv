package pl.kaitoudev.tabkeeper.service.user.security;

import java.security.SecureRandom;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class SecurityConfig {
  /** Supplies the shared password encoder for registration and login. */
  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  /** Supplies cryptographically secure randomness for refresh-token generation. */
  @Bean
  public SecureRandom secureRandom() {
    return new SecureRandom();
  }
}
