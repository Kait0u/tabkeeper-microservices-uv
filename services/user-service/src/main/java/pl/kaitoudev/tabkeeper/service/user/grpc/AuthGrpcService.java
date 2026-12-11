package pl.kaitoudev.tabkeeper.service.user.grpc;

import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import org.springframework.grpc.server.service.GrpcService;
import pl.kaitoudev.tabkeeper.proto.auth.v1.AuthServiceGrpc;
import pl.kaitoudev.tabkeeper.proto.auth.v1.AuthTokenResponse;
import pl.kaitoudev.tabkeeper.proto.auth.v1.LoginRequest;
import pl.kaitoudev.tabkeeper.proto.auth.v1.LogoutRequest;
import pl.kaitoudev.tabkeeper.proto.auth.v1.LogoutResponse;
import pl.kaitoudev.tabkeeper.proto.auth.v1.RefreshTokenRequest;
import pl.kaitoudev.tabkeeper.proto.auth.v1.ServiceCredentialsRequest;
import pl.kaitoudev.tabkeeper.proto.auth.v1.ServiceTokenResponse;
import pl.kaitoudev.tabkeeper.service.user.domain.model.AuthTokens;
import pl.kaitoudev.tabkeeper.service.user.domain.model.ServiceAccessToken;
import pl.kaitoudev.tabkeeper.service.user.domain.service.AuthService;
import pl.kaitoudev.tabkeeper.service.user.domain.service.ServiceAuthService;
import pl.kaitoudev.tabkeeper.shared.grpc.GrpcMappingUtils;

/**
 * Exposes authentication separately from user/profile operations; never logs request credentials.
 */
@GrpcService
@RequiredArgsConstructor
public class AuthGrpcService extends AuthServiceGrpc.AuthServiceImplBase {
  /** Standard bearer token type returned to clients. */
  private static final String TOKEN_TYPE = "Bearer";

  private final AuthService authService;
  private final ServiceAuthService serviceAuthService;

  /** Authenticates a machine without requiring an existing access token or user account. */
  @Override
  public void authenticateService(
      ServiceCredentialsRequest request, StreamObserver<ServiceTokenResponse> observer) {
    ServiceAccessToken token =
        serviceAuthService.authenticate(request.getClientId(), request.getClientSecret());

    ServiceTokenResponse response =
        ServiceTokenResponse.newBuilder()
            .setAccessToken(token.accessToken())
            .setTokenType(TOKEN_TYPE)
            .setExpiresAt(GrpcMappingUtils.toProtobufTimestamp(token.expiresAt()))
            .build();

    observer.onNext(response);
    observer.onCompleted();
  }

  /** Exchanges an email/password pair for a new independent login session. */
  @Override
  public void login(LoginRequest request, StreamObserver<AuthTokenResponse> observer) {
    AuthTokens tokens = authService.login(request.getEmail(), request.getPassword());

    observer.onNext(toResponse(tokens));
    observer.onCompleted();
  }

  /** Exchanges an opaque refresh credential without requiring a valid access token. */
  @Override
  public void refresh(RefreshTokenRequest request, StreamObserver<AuthTokenResponse> observer) {
    AuthTokens tokens = authService.refresh(request.getRefreshToken());

    observer.onNext(toResponse(tokens));
    observer.onCompleted();
  }

  /** Revokes the identified refresh family; repeated logout is successful. */
  @Override
  public void logout(LogoutRequest request, StreamObserver<LogoutResponse> observer) {
    authService.logout(request.getRefreshToken());

    observer.onNext(LogoutResponse.getDefaultInstance());
    observer.onCompleted();
  }

  /** Converts freshly issued credentials without embedding them in diagnostic messages. */
  private AuthTokenResponse toResponse(AuthTokens tokens) {
    return AuthTokenResponse.newBuilder()
        .setAccessToken(tokens.accessToken())
        .setTokenType(TOKEN_TYPE)
        .setAccessExpiresAt(GrpcMappingUtils.toProtobufTimestamp(tokens.accessExpiresAt()))
        .setRefreshToken(tokens.refreshToken())
        .setRefreshExpiresAt(GrpcMappingUtils.toProtobufTimestamp(tokens.refreshExpiresAt()))
        .build();
  }
}
