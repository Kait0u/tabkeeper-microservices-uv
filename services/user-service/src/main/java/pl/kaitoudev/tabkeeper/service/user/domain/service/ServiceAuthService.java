package pl.kaitoudev.tabkeeper.service.user.domain.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import pl.kaitoudev.tabkeeper.service.user.domain.exception.InvalidServiceCredentialsException;
import pl.kaitoudev.tabkeeper.service.user.domain.model.ServiceAccessToken;
import pl.kaitoudev.tabkeeper.service.user.security.ServiceAuthProperties;
import pl.kaitoudev.tabkeeper.shared.security.JwtPrincipalClaims;
import pl.kaitoudev.tabkeeper.shared.security.JwtProperties;
import pl.kaitoudev.tabkeeper.shared.security.SecretDigests;

/** Exchanges configured machine credentials for service JWTs, never user identities or sessions. */
@Service
@RequiredArgsConstructor
public class ServiceAuthService {
  private final ServiceAuthProperties properties;
  private final JwtProperties jwtProperties;
  private final JwtEncoder jwtEncoder;
  private final Clock clock;

  /** Derives the signed subject from verified credentials; callers cannot request permissions. */
  public ServiceAccessToken authenticate(String clientId, String clientSecret) {
    if (clientId == null
        || clientId.isBlank()
        || clientSecret == null
        || clientSecret.isBlank()
        || !SecretDigests.matches(clientSecret, properties.clientSecretHashes().get(clientId))) {
      throw new InvalidServiceCredentialsException();
    }

    Instant now = clock.instant();
    Instant expiresAt = now.plus(properties.tokenLifetime());
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(jwtProperties.issuer())
            .audience(List.of(jwtProperties.audience()))
            .subject(clientId)
            .issuedAt(now)
            .expiresAt(expiresAt)
            .id(UUID.randomUUID().toString())
            .claim(JwtPrincipalClaims.PRINCIPAL_TYPE, JwtPrincipalClaims.SERVICE)
            .build();
    JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();

    String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

    return new ServiceAccessToken(token, expiresAt);
  }
}
