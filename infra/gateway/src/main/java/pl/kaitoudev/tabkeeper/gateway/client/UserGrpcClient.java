package pl.kaitoudev.tabkeeper.gateway.client;

import java.time.Duration;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import pl.kaitoudev.tabkeeper.gateway.client.security.GrpcTokenRelay;
import pl.kaitoudev.tabkeeper.gateway.domain.user.UserDetails;
import pl.kaitoudev.tabkeeper.gateway.domain.user.UserLookupDetails;
import pl.kaitoudev.tabkeeper.proto.user.v1.CreateUserRequest;
import pl.kaitoudev.tabkeeper.proto.user.v1.FindUserByEmailRequest;
import pl.kaitoudev.tabkeeper.proto.user.v1.GetUserRequest;
import pl.kaitoudev.tabkeeper.proto.user.v1.UserInfo;
import pl.kaitoudev.tabkeeper.proto.user.v1.UserLookupInfo;
import pl.kaitoudev.tabkeeper.proto.user.v1.UserServiceGrpc;
import pl.kaitoudev.tabkeeper.shared.grpc.GrpcMappingUtils;
import pl.kaitoudev.tabkeeper.shared.grpc.availability.GrpcStubHolder;

@Component
@RequiredArgsConstructor
public class UserGrpcClient {

  private final GrpcStubHolder<UserServiceGrpc.UserServiceBlockingStub> holder;
  private final GrpcTokenRelay tokenRelay;

  /** Resolves an invitee by exact email using the caller's verified user token. */
  public UserLookupDetails findUserByEmail(String email) {
    FindUserByEmailRequest request = FindUserByEmailRequest.newBuilder().setEmail(email).build();

    UserLookupInfo response =
        tokenRelay
            .authenticated(holder.getStub())
            .withDeadlineAfter(Duration.ofSeconds(3))
            .findUserByEmail(request);

    return new UserLookupDetails(UUID.fromString(response.getUserId()), response.getDisplayName());
  }

  public UserDetails getUser(String userId) {
    GetUserRequest request = GetUserRequest.newBuilder().setUserId(userId).build();

    UserInfo response =
        tokenRelay
            .authenticated(holder.getStub())
            .withDeadlineAfter(Duration.ofSeconds(3))
            .getUser(request);

    return UserDetails.builder()
        .userId(UUID.fromString(response.getUserId()))
        .displayName(response.getDisplayName())
        .email(response.getEmail())
        .createdAt(GrpcMappingUtils.fromProtobufTimestamp(response.getCreatedTs()))
        .build();
  }

  public UserDetails createUser(String displayName, String email, String plainPassword) {
    CreateUserRequest request =
        CreateUserRequest.newBuilder()
            .setDisplayName(displayName)
            .setEmail(email)
            .setPassword(plainPassword)
            .build();

    UserInfo response =
        holder.getStub().withDeadlineAfter(Duration.ofSeconds(5)).createUser(request);

    return UserDetails.builder()
        .userId(UUID.fromString(response.getUserId()))
        .displayName(displayName)
        .email(email)
        .createdAt(GrpcMappingUtils.fromProtobufTimestamp(response.getCreatedTs()))
        .build();
  }
}
