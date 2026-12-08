package pl.kaitoudev.tabkeeper.gateway.client;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import pl.kaitoudev.tabkeeper.gateway.domain.auth.AuthTokenDetails;
import pl.kaitoudev.tabkeeper.proto.auth.v1.AuthServiceGrpc;
import pl.kaitoudev.tabkeeper.proto.auth.v1.AuthTokenResponse;
import pl.kaitoudev.tabkeeper.proto.auth.v1.LoginRequest;
import pl.kaitoudev.tabkeeper.proto.auth.v1.LogoutRequest;
import pl.kaitoudev.tabkeeper.proto.auth.v1.RefreshTokenRequest;
import pl.kaitoudev.tabkeeper.proto.user.v1.UserServiceGrpc;
import pl.kaitoudev.tabkeeper.shared.grpc.GrpcMappingUtils;
import pl.kaitoudev.tabkeeper.shared.grpc.availability.GrpcStubHolder;

/** Calls Auth RPCs over the existing discovery-managed User Service channel. */
@Component
@RequiredArgsConstructor
public class AuthGrpcClient {
  /** Deadline for authentication commands, matching existing gateway write calls. */
  private static final Duration WRITE_TIMEOUT = Duration.ofSeconds(5);

  private final GrpcStubHolder<UserServiceGrpc.UserServiceBlockingStub> holder;

  /** Exchanges credentials for a new session without logging passwords or issued tokens. */
  public AuthTokenDetails login(String email, String password) {
    LoginRequest request =
        LoginRequest.newBuilder().setEmail(email).setPassword(password).build();

    AuthTokenResponse response = authStub().login(request);

    return toAuthTokenDetails(response);
  }

  /** Rotates a refresh credential; no application-level retry is performed. */
  public AuthTokenDetails refresh(String refreshToken) {
    RefreshTokenRequest request =
        RefreshTokenRequest.newBuilder().setRefreshToken(refreshToken).build();

    AuthTokenResponse response = authStub().refresh(request);

    return toAuthTokenDetails(response);
  }

  /** Revokes the session identified by the supplied refresh credential. */
  public void logout(String refreshToken) {
    LogoutRequest request =
        LogoutRequest.newBuilder().setRefreshToken(refreshToken).build();

    authStub().logout(request);
  }

  /** Builds a lightweight stub from the current channel without owning a second connection. */
  private AuthServiceGrpc.AuthServiceBlockingStub authStub() {
    return AuthServiceGrpc.newBlockingStub(holder.current().managedChannel())
        .withDeadlineAfter(WRITE_TIMEOUT);
  }

  /** Maps protobuf credentials and expiry timestamps into the gateway's domain representation. */
  private AuthTokenDetails toAuthTokenDetails(AuthTokenResponse response) {
    return new AuthTokenDetails(
        response.getAccessToken(),
        response.getTokenType(),
        GrpcMappingUtils.fromProtobufTimestamp(response.getAccessExpiresAt()),
        response.getRefreshToken(),
        GrpcMappingUtils.fromProtobufTimestamp(response.getRefreshExpiresAt()));
  }
}
