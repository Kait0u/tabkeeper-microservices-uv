package pl.kaitoudev.tabkeeper.shared.security;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import javax.crypto.SecretKey;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** Explicitly imported, transport-independent access-token verification; no HTTP access rules. */
@Configuration(proxyBeanMethods = false)
@Import(JwtKeyConfig.class)
public class JwtVerificationConfig {
  /** Pins HS256 and validates timestamps, issuer, audience, and the required expiry claim. */
  @Bean
  JwtDecoder jwtDecoder(SecretKey jwtSecretKey, JwtProperties properties) {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withSecretKey(jwtSecretKey).macAlgorithm(MacAlgorithm.HS256).build();

    JwtIssuerValidator issuerValidator = new JwtIssuerValidator(properties.issuer());
    JwtClaimValidator<List<String>> audienceValidator =
        new JwtClaimValidator<>(
            JwtClaimNames.AUD,
            audiences -> audiences != null && audiences.contains(properties.audience()));
    JwtClaimValidator<Instant> expiryRequiredValidator =
        new JwtClaimValidator<>(JwtClaimNames.EXP, Objects::nonNull);

    decoder.setJwtValidator(
        JwtValidators.createDefaultWithValidators(
            List.of(issuerValidator, audienceValidator, expiryRequiredValidator)));

    return decoder;
  }
}
