package pl.kaitoudev.tabkeeper.service.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.LocalGrpcServerPort;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncodingException;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import pl.kaitoudev.tabkeeper.proto.auth.v1.AuthServiceGrpc;
import pl.kaitoudev.tabkeeper.proto.auth.v1.AuthTokenResponse;
import pl.kaitoudev.tabkeeper.proto.auth.v1.LoginRequest;
import pl.kaitoudev.tabkeeper.proto.auth.v1.LogoutRequest;
import pl.kaitoudev.tabkeeper.proto.auth.v1.RefreshTokenRequest;
import pl.kaitoudev.tabkeeper.service.user.domain.entity.User;
import pl.kaitoudev.tabkeeper.service.user.domain.entity.UserCredential;
import pl.kaitoudev.tabkeeper.service.user.domain.exception.InvalidCredentialsException;
import pl.kaitoudev.tabkeeper.service.user.domain.exception.InvalidRefreshTokenException;
import pl.kaitoudev.tabkeeper.service.user.domain.model.AuthTokens;
import pl.kaitoudev.tabkeeper.service.user.domain.repository.RefreshSessionRepository;
import pl.kaitoudev.tabkeeper.service.user.domain.repository.RefreshTokenRepository;
import pl.kaitoudev.tabkeeper.service.user.domain.repository.UserRepository;
import pl.kaitoudev.tabkeeper.service.user.domain.service.AuthService;
import pl.kaitoudev.tabkeeper.service.user.security.AuthProperties;

/**
 * Exercises authentication transactions against PostgreSQL without other microservices or a
 * broker.
 */
@Slf4j
@SpringBootTest(
    properties = {
        "spring.grpc.server.port=0",
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "spring.jpa.show-sql=false"
    })
@Sql(scripts = {"classpath:sql/user/cleanup.sql", "classpath:sql/user/get-user-by-id.sql"})
@Sql(
    scripts = "classpath:sql/user/cleanup.sql",
    executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class AuthServiceIntegrationTests extends AbstractTestcontainersTest {

  /**
   * Account provided by the per-test SQL fixture.
   */
  private static final UUID USER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

  /**
   * Email belonging to the fixture account.
   */
  private static final String EMAIL = "test.user@example.com";

  /**
   * Test-only password; production secrets are never loaded.
   */
  private static final String PASSWORD = "road-trip-test-password";

  @Autowired
  private AuthService authService;
  @Autowired
  private UserRepository userRepository;
  @Autowired
  private RefreshSessionRepository sessionRepository;
  @Autowired
  private RefreshTokenRepository tokenRepository;
  @Autowired
  private PasswordEncoder passwordEncoder;
  @Autowired
  private AuthProperties properties;
  @MockitoBean
  private Clock clock;
  @MockitoSpyBean
  private JwtEncoder jwtEncoder;
  @LocalGrpcServerPort
  private int grpcPort;

  /**
   * Adds a real BCrypt credential and fixes auth time without sharing transaction state.
   */
  @BeforeEach
  void setUp() {
    when(clock.instant())
        .thenAnswer(invocation -> Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
    User user = userRepository.findById(USER_ID).orElseThrow();
    user.setCredentials(UserCredential.ofPasswordHash(passwordEncoder.encode(PASSWORD)));
    userRepository.saveAndFlush(user);
  }

  /**
   * Verifies signature/claims and proves only refresh digests are persisted.
   */
  @Test
  void loginIssuesSignedUserTokenAndStoresOnlyRefreshDigest() {
    log.info("Login issues a signed access token and independent refresh session.");
    AuthTokens tokens = authService.login(EMAIL.toUpperCase(java.util.Locale.ROOT), PASSWORD);
    Jwt jwt = decoder().decode(tokens.accessToken());

    assertThat(jwt.getSubject()).isEqualTo(USER_ID.toString());
    assertThat(jwt.getAudience()).containsExactly(properties.audience());
    assertThat(jwt.getClaimAsString("principal_type")).isEqualTo("user");
    assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
    assertThat(jwt.getExpiresAt()).isEqualTo(tokens.accessExpiresAt());
    assertThat(jwt.getIssuedAt().plus(properties.accessTokenLifetime()))
        .isEqualTo(tokens.accessExpiresAt());
    assertThat(jwt.getIssuedAt().plus(properties.refreshTokenLifetime()))
        .isEqualTo(tokens.refreshExpiresAt());
    assertThat(jwt.getClaims()).doesNotContainKeys("password", "email", "roles");
    assertThat(sessionRepository.count()).isEqualTo(1);
    assertThat(tokenRepository.findAll())
        .singleElement()
        .satisfies(
            token -> {
              assertThat(token.getTokenHash()).hasSize(64).isNotEqualTo(tokens.refreshToken());
              assertThat(token.isConsumed()).isFalse();
            });
    assertThat(tokens.toString()).doesNotContain(tokens.accessToken(), tokens.refreshToken());
    assertThat(properties.toString()).doesNotContain(properties.jwtSecret());
  }

  /**
   * Unknown account, wrong password, and disabled account expose the same domain error.
   */
  @Test
  void invalidCredentialsNeverCreateSessions() {
    assertThatThrownBy(() -> authService.login(EMAIL, "wrong-password"))
        .isInstanceOf(InvalidCredentialsException.class)
        .hasMessage("Invalid email or password.");

    assertThatThrownBy(() -> authService.login("unknown@example.com", PASSWORD))
        .isInstanceOf(InvalidCredentialsException.class)
        .hasMessage("Invalid email or password.");

    User user = userRepository.findById(USER_ID).orElseThrow();
    user.setStatus(User.Status.DISABLED);
    userRepository.saveAndFlush(user);

    assertThatThrownBy(() -> authService.login(EMAIL, PASSWORD))
        .isInstanceOf(InvalidCredentialsException.class)
        .hasMessage("Invalid email or password.");
    assertThat(sessionRepository.count()).isZero();
    assertThat(tokenRepository.count()).isZero();
  }

  /**
   * Refresh replaces both credentials while preserving the original session expiry.
   */
  @Test
  void refreshRotatesTokensWithoutExtendingSession() {
    AuthTokens first = authService.login(EMAIL, PASSWORD);
    AuthTokens second = authService.refresh(first.refreshToken());

    assertThat(second.accessToken()).isNotEqualTo(first.accessToken());
    assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
    assertThat(second.refreshExpiresAt()).isEqualTo(first.refreshExpiresAt());
    assertThat(tokenRepository.findAll())
        .hasSize(2)
        .filteredOn(token -> token.isConsumed())
        .hasSize(1);
    assertThat(decoder().decode(second.accessToken()).getSubject()).isEqualTo(USER_ID.toString());
  }

  /**
   * Replay revocation must survive the authentication exception and invalidate the newest token.
   */
  @Test
  void reusedRefreshTokenRevokesItsEntireFamilyButNotOtherLogins() {
    log.info("A replay commits family revocation even though the request fails.");
    AuthTokens first = authService.login(EMAIL, PASSWORD);
    AuthTokens independent = authService.login(EMAIL, PASSWORD);
    AuthTokens rotated = authService.refresh(first.refreshToken());

    assertThatThrownBy(() -> authService.refresh(first.refreshToken()))
        .isInstanceOf(InvalidRefreshTokenException.class);
    assertThatThrownBy(() -> authService.refresh(rotated.refreshToken()))
        .isInstanceOf(InvalidRefreshTokenException.class);
    assertThat(authService.refresh(independent.refreshToken()).accessToken()).isNotBlank();
  }

  /**
   * Session expiry prevents renewal and access tokens never outlive their session.
   */
  @Test
  void expiredSessionsCannotRefreshAndLastAccessTokenIsCappedAtSessionExpiry() {
    AuthTokens first = authService.login(EMAIL, PASSWORD);
    when(clock.instant()).thenReturn(first.refreshExpiresAt().minusSeconds(1));
    AuthTokens last = authService.refresh(first.refreshToken());

    assertThat(last.accessExpiresAt()).isEqualTo(first.refreshExpiresAt());
    when(clock.instant()).thenReturn(first.refreshExpiresAt());
    assertThatThrownBy(() -> authService.refresh(last.refreshToken()))
        .isInstanceOf(InvalidRefreshTokenException.class);
  }

  /**
   * A disabled account cannot use a previously issued refresh session.
   */
  @Test
  void disablingUserPreventsRefresh() {
    AuthTokens first = authService.login(EMAIL, PASSWORD);
    User user = userRepository.findById(USER_ID).orElseThrow();
    user.setStatus(User.Status.DISABLED);
    userRepository.saveAndFlush(user);

    assertThatThrownBy(() -> authService.refresh(first.refreshToken()))
        .isInstanceOf(InvalidRefreshTokenException.class);
    assertThat(sessionRepository.findAll())
        .singleElement()
        .satisfies(session -> assertThat(session.getRevokedAt()).isNotNull());
  }

  /**
   * Logout is repeatable, revokes one family, and does not invalidate already-issued JWTs.
   */
  @Test
  void logoutRevokesOnlyThePresentedSession() {
    AuthTokens first = authService.login(EMAIL, PASSWORD);
    AuthTokens independent = authService.login(EMAIL, PASSWORD);

    authService.logout(first.refreshToken());
    authService.logout(first.refreshToken());
    authService.logout("unknown");

    assertThatThrownBy(() -> authService.refresh(first.refreshToken()))
        .isInstanceOf(InvalidRefreshTokenException.class);
    assertThat(authService.refresh(independent.refreshToken()).accessToken()).isNotBlank();
    assertThat(decoder().decode(first.accessToken()).getSubject()).isEqualTo(USER_ID.toString());
  }

  /**
   * Two exchanges of the same credential cannot create two successful successors.
   */
  @Test
  void concurrentRefreshesHaveOneWinnerAndReplayRevokesThatSession() throws Exception {
    log.info("Concurrent refresh attempts serialize on the same PostgreSQL session row.");
    AuthTokens first = authService.login(EMAIL, PASSWORD);

    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      CyclicBarrier start = new CyclicBarrier(2);
      Callable<AuthTokens> refresh =
          () -> {
            start.await();
            try {
              return authService.refresh(first.refreshToken());
            } catch (InvalidRefreshTokenException exception) {
              return null;
            }
          };
      List<Future<AuthTokens>> results = executor.invokeAll(List.of(refresh, refresh));
      AuthTokens firstResult = results.getFirst().get();
      AuthTokens secondResult = results.getLast().get();

      assertThat(List.of(firstResult != null, secondResult != null))
          .containsExactlyInAnyOrder(true, false);

      AuthTokens winner = firstResult != null ? firstResult : secondResult;

      assertThatThrownBy(() -> authService.refresh(winner.refreshToken()))
          .isInstanceOf(InvalidRefreshTokenException.class);
      assertThat(tokenRepository.count()).isEqualTo(2);
    }
  }

  /**
   * A modified signature is rejected by the shared-secret verifier.
   */
  @Test
  void alteredAccessTokenFailsVerification() {
    AuthTokens tokens = authService.login(EMAIL, PASSWORD);
    String[] sections = tokens.accessToken().split("\\.");
    char replacement = sections[2].charAt(0) == 'A' ? 'B' : 'A';
    String altered = sections[0] + "." + sections[1] + "." + replacement + sections[2].substring(1);

    assertThatThrownBy(() -> decoder().decode(altered)).isInstanceOf(JwtException.class);
  }

  /**
   * Arbitrary or malformed refresh credentials cannot create sessions.
   */
  @Test
  void unknownAndMalformedRefreshTokensAreRejected() {
    assertThatThrownBy(() -> authService.refresh("invalid"))
        .isInstanceOf(InvalidRefreshTokenException.class);
    assertThatThrownBy(() -> authService.refresh("x".repeat(43)))
        .isInstanceOf(InvalidRefreshTokenException.class);
    assertThat(sessionRepository.count()).isZero();
  }

  /**
   * Signing failures roll back token consumption so a legitimate refresh remains usable.
   */
  @Test
  void signingFailureRollsBackRefreshRotation() {
    AuthTokens first = authService.login(EMAIL, PASSWORD);

    doThrow(new JwtEncodingException("Simulated signing failure")).when(jwtEncoder).encode(any());
    assertThatThrownBy(() -> authService.refresh(first.refreshToken()))
        .isInstanceOf(JwtEncodingException.class);
    assertThat(tokenRepository.findAll())
        .singleElement()
        .satisfies(token -> assertThat(token.isConsumed()).isFalse());

    doCallRealMethod().when(jwtEncoder).encode(any());
    assertThat(authService.refresh(first.refreshToken()).refreshToken())
        .isNotEqualTo(first.refreshToken());
  }

  /**
   * Exercises the registered Auth RPCs and the shared advice over a real local gRPC connection.
   */
  @Test
  void grpcLoginRefreshAndLogoutUseTheSeparateAuthService() throws InterruptedException {
    ManagedChannel channel =
        ManagedChannelBuilder.forAddress("localhost", grpcPort).usePlaintext().build();

    try {
      AuthServiceGrpc.AuthServiceBlockingStub auth =
          AuthServiceGrpc.newBlockingStub(channel).withDeadlineAfter(10, TimeUnit.SECONDS);
      assertThatThrownBy(
          () ->
              auth.login(
                  LoginRequest.newBuilder()
                      .setEmail(EMAIL)
                      .setPassword("wrong-password")
                      .build()))
          .isInstanceOfSatisfying(
              StatusRuntimeException.class,
              exception ->
                  assertThat(exception.getStatus().getCode())
                      .isEqualTo(Status.Code.UNAUTHENTICATED));

      AuthTokenResponse login =
          auth.login(LoginRequest.newBuilder().setEmail(EMAIL).setPassword(PASSWORD).build());
      assertThat(login.getTokenType()).isEqualTo("Bearer");
      assertThat(decoder().decode(login.getAccessToken()).getSubject())
          .isEqualTo(USER_ID.toString());

      AuthTokenResponse refreshed =
          auth.refresh(
              RefreshTokenRequest.newBuilder().setRefreshToken(login.getRefreshToken()).build());
      assertThat(refreshed.getRefreshToken()).isNotEqualTo(login.getRefreshToken());

      auth.logout(LogoutRequest.newBuilder().setRefreshToken(refreshed.getRefreshToken()).build());
      assertThatThrownBy(
          () ->
              auth.refresh(
                  RefreshTokenRequest.newBuilder()
                      .setRefreshToken(refreshed.getRefreshToken())
                      .build()))
          .isInstanceOfSatisfying(
              StatusRuntimeException.class,
              exception ->
                  assertThat(exception.getStatus().getCode())
                      .isEqualTo(Status.Code.UNAUTHENTICATED));
    } finally {
      channel.shutdownNow().awaitTermination(10, TimeUnit.SECONDS);
    }
  }

  /**
   * Builds an independent library verifier pinned to HS256 and the shared test secret.
   */
  private NimbusJwtDecoder decoder() {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withSecretKey(
                new SecretKeySpec(
                    properties.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"))
            .macAlgorithm(MacAlgorithm.HS256)
            .build();
    decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));

    return decoder;
  }
}
