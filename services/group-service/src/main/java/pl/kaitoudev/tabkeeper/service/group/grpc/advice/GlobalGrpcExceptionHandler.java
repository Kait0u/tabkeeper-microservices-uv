package pl.kaitoudev.tabkeeper.service.group.grpc.advice;

import io.grpc.Status;
import lombok.extern.slf4j.Slf4j;
import org.springframework.grpc.server.advice.GrpcAdvice;
import org.springframework.grpc.server.advice.GrpcExceptionHandler;
import pl.kaitoudev.tabkeeper.shared.security.exception.ForbiddenOperationException;
import pl.kaitoudev.tabkeeper.shared.security.exception.UnauthenticatedCallerException;

@Slf4j
@GrpcAdvice
public class GlobalGrpcExceptionHandler {
  /** Maps membership, ownership, and actor mismatch failures to permission denial. */
  @GrpcExceptionHandler(ForbiddenOperationException.class)
  public Status handleForbidden(ForbiddenOperationException exception) {
    return Status.PERMISSION_DENIED.withDescription(exception.getMessage());
  }

  /** Rejects operations without verified user identity. */
  @GrpcExceptionHandler(UnauthenticatedCallerException.class)
  public Status handleUnauthenticated(UnauthenticatedCallerException exception) {
    return Status.UNAUTHENTICATED.withDescription(exception.getMessage());
  }

  @GrpcExceptionHandler(Exception.class)
  public Status handleUnexpected(Exception ex) {
    log.error("Unhandled gRPC service exception", ex);

    return Status.INTERNAL.withDescription("An internal service error occurred.");
  }
}
