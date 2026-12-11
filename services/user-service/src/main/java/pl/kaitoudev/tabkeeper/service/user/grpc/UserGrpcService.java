package pl.kaitoudev.tabkeeper.service.user.grpc;

import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.grpc.server.service.GrpcService;
import pl.kaitoudev.tabkeeper.proto.user.v1.CreateUserRequest;
import pl.kaitoudev.tabkeeper.proto.user.v1.FindUserByEmailRequest;
import pl.kaitoudev.tabkeeper.proto.user.v1.GetUserRequest;
import pl.kaitoudev.tabkeeper.proto.user.v1.UserInfo;
import pl.kaitoudev.tabkeeper.proto.user.v1.UserLookupInfo;
import pl.kaitoudev.tabkeeper.proto.user.v1.UserServiceGrpc;
import pl.kaitoudev.tabkeeper.service.user.domain.entity.User;
import pl.kaitoudev.tabkeeper.service.user.domain.exception.EmailAlreadyTakenException;
import pl.kaitoudev.tabkeeper.service.user.domain.service.UserService;
import pl.kaitoudev.tabkeeper.shared.grpc.GrpcMappingUtils;
import pl.kaitoudev.tabkeeper.shared.security.grpc.GrpcAuthenticationContext;

@Slf4j
@GrpcService
@RequiredArgsConstructor
public class UserGrpcService extends UserServiceGrpc.UserServiceImplBase {

  private final UserService userService;

  /** Allows authenticated people to resolve an invitee without disclosing full profile data. */
  @Override
  public void findUserByEmail(
      FindUserByEmailRequest request, StreamObserver<UserLookupInfo> observer) {
    GrpcAuthenticationContext.requireUserId();
    Optional<User> user = userService.findUserByEmail(request.getEmail());

    if (user.isEmpty()) {
      observer.onError(Status.NOT_FOUND.withDescription("User not found.").asRuntimeException());
      return;
    }

    UserLookupInfo response =
        UserLookupInfo.newBuilder()
            .setUserId(user.get().getId().toString())
            .setDisplayName(user.get().getDisplayName())
            .build();

    observer.onNext(response);
    observer.onCompleted();
  }

  @Override
  public void getUser(GetUserRequest request, StreamObserver<UserInfo> responseObserver) {
    String id = request.getUserId();

    if (!GrpcAuthenticationContext.isService()) {
      GrpcAuthenticationContext.requireSameUser(UUID.fromString(id));
    }

    Optional<User> optUser = userService.getUserById(id);

    if (optUser.isEmpty()) {
      responseObserver.onError(
          Status.NOT_FOUND
              .withDescription("User %s not found.".formatted(id))
              .asRuntimeException());
      return;
    }

    User user = optUser.get();

    UserInfo response =
        UserInfo.newBuilder()
            .setUserId(user.getId().toString())
            .setDisplayName(user.getDisplayName())
            .setEmail(user.getEmail())
            .setCreatedTs(GrpcMappingUtils.toProtobufTimestamp(user.getCreatedTimestamp()))
            .build();

    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  @Override
  public void createUser(CreateUserRequest request, StreamObserver<UserInfo> responseObserver) {

    String displayName = request.getDisplayName();
    String email = request.getEmail();
    String plainPassword = request.getPassword();

    User user;
    try {
      user = userService.createUser(displayName, email, plainPassword);
    } catch (EmailAlreadyTakenException ex) {
      responseObserver.onError(
          Status.ALREADY_EXISTS
              .withCause(ex)
              .withDescription(ex.getMessage())
              .asRuntimeException());
      return;
    }

    UserInfo response =
        UserInfo.newBuilder()
            .setUserId(user.getId().toString())
            .setDisplayName(displayName)
            .setEmail(email)
            .setCreatedTs(GrpcMappingUtils.toProtobufTimestamp(user.getCreatedTimestamp()))
            .build();

    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }
}
