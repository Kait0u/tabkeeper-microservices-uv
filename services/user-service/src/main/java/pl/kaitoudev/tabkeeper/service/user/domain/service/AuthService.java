package pl.kaitoudev.tabkeeper.service.user.domain.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.kaitoudev.tabkeeper.service.user.domain.entity.RefreshSession;
import pl.kaitoudev.tabkeeper.service.user.domain.entity.RefreshToken;
import pl.kaitoudev.tabkeeper.service.user.domain.entity.User;
import pl.kaitoudev.tabkeeper.service.user.domain.entity.UserCredential;
import pl.kaitoudev.tabkeeper.service.user.domain.exception.InvalidCredentialsException;
import pl.kaitoudev.tabkeeper.service.user.domain.exception.InvalidRefreshTokenException;
import pl.kaitoudev.tabkeeper.service.user.domain.model.AuthTokens;
import pl.kaitoudev.tabkeeper.service.user.domain.repository.RefreshSessionRepository;
import pl.kaitoudev.tabkeeper.service.user.domain.repository.RefreshTokenRepository;
import pl.kaitoudev.tabkeeper.service.user.domain.repository.UserRepository;
import pl.kaitoudev.tabkeeper.service.user.security.AuthProperties;
import pl.kaitoudev.tabkeeper.shared.security.JwtProperties;

/**
 * Owns credential verification, user JWT issuance, and independent rotating login sessions.
 */
@Service
@Slf4j
public class AuthService {

  /**
   * Entropy of each opaque refresh credential.
   */
  private static final int REFRESH_TOKEN_BYTES = 32;

  /**
   * Unpadded URL-safe Base64 length for a 32-byte credential.
   */
  private static final int REFRESH_TOKEN_LENGTH = 43;

  /**
   * Maximum password size supported by the existing BCrypt credential scheme.
   */
  private static final int BCRYPT_MAX_PASSWORD_BYTES = 72;

  /**
   * Digest algorithm used only for high-entropy refresh credentials, not passwords.
   */
  private static final String TOKEN_DIGEST_ALGORITHM = "SHA-256";

  /**
   * Claim distinguishing people from future authenticated service identities.
   */
  private static final String PRINCIPAL_TYPE_CLAIM = "principal_type";

  /**
   * User principal marker; no roles or memberships are embedded.
   */
  private static final String USER_PRINCIPAL_TYPE = "user";

  private final PasswordEncoder passwordEncoder;
  private final UserRepository userRepository;
  private final RefreshSessionRepository sessionRepository;
  private final RefreshTokenRepository tokenRepository;
  private final JwtEncoder jwtEncoder;
  private final AuthProperties properties;
  private final JwtProperties jwtProperties;
  private final Clock clock;
  private final SecureRandom secureRandom;

  /**
   * Performs a real BCrypt comparison even when an email has no account, reducing timing leakage.
   */
  private final String unknownUserPasswordHash;

  /**
   * Initializes authentication collaborators and a dummy hash for unknown-account verification.
   */
  public AuthService(
      PasswordEncoder passwordEncoder,
      UserRepository userRepository,
      RefreshSessionRepository sessionRepository,
      RefreshTokenRepository tokenRepository,
      JwtEncoder jwtEncoder,
      AuthProperties properties,
      JwtProperties jwtProperties,
      SecureRandom secureRandom,
      Clock clock) {
    this.passwordEncoder = passwordEncoder;
    this.userRepository = userRepository;
    this.sessionRepository = sessionRepository;
    this.tokenRepository = tokenRepository;
    this.jwtEncoder = jwtEncoder;
    this.properties = properties;
    this.jwtProperties = jwtProperties;
    this.clock = clock;
    this.secureRandom = secureRandom;
    this.unknownUserPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
  }

  /**
   * Hashes a registration password using the existing password-encoding policy.
   */
  public UserCredential createCredential(String password) {
    return UserCredential.ofPasswordHash(passwordEncoder.encode(password));
  }

  /**
   * Checks credentials and creates an independent refresh family for an active account.
   */
  @Transactional
  public AuthTokens login(String email, String password) {
    if (email == null
        || email.isBlank()
        || password == null
        || password.isBlank()
        || password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
      throw new InvalidCredentialsException();
    }

    User user = userRepository.findByEmailIgnoreCase(email.strip()).orElse(null);
    String passwordHash =
        user != null && user.getCredentials() != null
            ? user.getCredentials().getPasswordHash()
            : unknownUserPasswordHash;
    boolean matches = passwordEncoder.matches(password, passwordHash);

    if (!matches
        || user == null
        || user.getCredentials() == null
        || user.getStatus() != User.Status.ACTIVE) {
      throw new InvalidCredentialsException();
    }

    Instant now = clock.instant();
    RefreshSession session =
        sessionRepository.save(
            new RefreshSession(user.getId(), now.plus(properties.refreshTokenLifetime())));
    AuthTokens tokens = issueTokens(session, now);

    log.info("Created auth session {} for user {}", session.getId(), user.getId());

    return tokens;
  }

  /**
   * Rotates a credential under its session lock; reused credentials revoke the entire family.
   *
   * <p>Authentication rejection must commit replay revocation rather than roll it back.
   * Signing/persistence failures still roll back the rotation normally.
   */
  @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
  public AuthTokens refresh(String refreshToken) {
    String hash = hashPresentedToken(refreshToken);
    UUID sessionId =
        tokenRepository.findSessionIdByHash(hash).orElseThrow(InvalidRefreshTokenException::new);
    RefreshSession session =
        sessionRepository
            .findByIdForUpdate(sessionId)
            .orElseThrow(InvalidRefreshTokenException::new);
    RefreshToken token =
        tokenRepository.findById(hash).orElseThrow(InvalidRefreshTokenException::new);
    Instant now = clock.instant();

    if (token.isConsumed() || !session.isActive(now)) {
      session.revoke(now);
      throw new InvalidRefreshTokenException();
    }

    User user = userRepository.findById(session.getUserId()).orElse(null);

    if (user == null || user.getStatus() != User.Status.ACTIVE) {
      session.revoke(now);
      throw new InvalidRefreshTokenException();
    }

    token.consume();
    AuthTokens tokens = issueTokens(session, now);
    log.info("Rotated refresh credential for auth session {}", session.getId());

    return tokens;
  }

  /**
   * Revokes the session identified by any of its refresh credentials, including a consumed one.
   * Unknown credentials are an idempotent no-op; other login sessions remain active.
   */
  @Transactional
  public void logout(String refreshToken) {
    if (refreshToken == null || refreshToken.length() != REFRESH_TOKEN_LENGTH) {
      return;
    }

    tokenRepository
        .findSessionIdByHash(hashToken(refreshToken))
        .flatMap(sessionRepository::findByIdForUpdate)
        .ifPresent(
            session -> {
              session.revoke(clock.instant());
              log.info("Revoked auth session {}", session.getId());
            });
  }

  /**
   * Signs a user access token and stores only the newly generated refresh credential's digest.
   */
  private AuthTokens issueTokens(RefreshSession session, Instant now) {
    Instant accessExpiresAt = now.plus(properties.accessTokenLifetime());
    if (accessExpiresAt.isAfter(session.getExpiresAt())) {
      accessExpiresAt = session.getExpiresAt();
    }

    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(jwtProperties.issuer())
            .audience(List.of(jwtProperties.audience()))
            .subject(session.getUserId().toString())
            .issuedAt(now)
            .expiresAt(accessExpiresAt)
            .id(UUID.randomUUID().toString())
            .claim(PRINCIPAL_TYPE_CLAIM, USER_PRINCIPAL_TYPE)
            .build();
    JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
    String accessToken =
        jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

    byte[] randomBytes = new byte[REFRESH_TOKEN_BYTES];
    secureRandom.nextBytes(randomBytes);
    String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    tokenRepository.save(new RefreshToken(hashToken(refreshToken), session.getId()));

    return new AuthTokens(accessToken, accessExpiresAt, refreshToken, session.getExpiresAt());
  }

  /**
   * Bounds untrusted credential input before resolving a refresh session.
   */
  private String hashPresentedToken(String token) {
    if (token == null || token.length() != REFRESH_TOKEN_LENGTH) {
      throw new InvalidRefreshTokenException();
    }
    return hashToken(token);
  }

  /**
   * Digests an opaque high-entropy credential using a JVM-required algorithm.
   */
  private String hashToken(String token) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance(TOKEN_DIGEST_ALGORITHM)
                  .digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("The JVM does not support SHA-256.", exception);
    }
  }
}
