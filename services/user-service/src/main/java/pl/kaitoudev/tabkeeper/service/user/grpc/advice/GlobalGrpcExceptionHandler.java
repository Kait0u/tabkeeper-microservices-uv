package pl.kaitoudev.tabkeeper.service.user.grpc.advice;

import io.grpc.Status;
import lombok.extern.slf4j.Slf4j;
import org.springframework.grpc.server.advice.GrpcAdvice;
import org.springframework.grpc.server.advice.GrpcExceptionHandler;
import pl.kaitoudev.tabkeeper.service.user.domain.exception.InvalidCredentialsException;
import pl.kaitoudev.tabkeeper.service.user.domain.exception.InvalidRefreshTokenException;

/** Maps authentication domain failures without exposing credentials or account state. */
@Slf4j
@GrpcAdvice
public class GlobalGrpcExceptionHandler {
  /** Rejects invalid logins with a generic authentication error. */
  @GrpcExceptionHandler(InvalidCredentialsException.class)
  public Status handleInvalidCredentials(InvalidCredentialsException exception) {
    return Status.UNAUTHENTICATED.withDescription(exception.getMessage());
  }

  /** Rejects unknown, expired, revoked, or reused refresh credentials uniformly. */
  @GrpcExceptionHandler(InvalidRefreshTokenException.class)
  public Status handleInvalidRefreshToken(InvalidRefreshTokenException exception) {
    return Status.UNAUTHENTICATED.withDescription(exception.getMessage());
  }

  /** Hides internal failures and logs only their type to avoid leaking authentication secrets. */
  @GrpcExceptionHandler(Exception.class)
  public Status handleUnexpected(Exception exception) {
    log.error("Unhandled gRPC service exception of type {}", exception.getClass().getSimpleName());
    return Status.INTERNAL.withDescription("An internal service error occurred.");
  }
}
