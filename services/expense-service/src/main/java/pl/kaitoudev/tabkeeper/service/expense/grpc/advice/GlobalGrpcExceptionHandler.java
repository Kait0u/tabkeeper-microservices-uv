package pl.kaitoudev.tabkeeper.service.expense.grpc.advice;

import io.grpc.Status;
import lombok.extern.slf4j.Slf4j;
import org.springframework.grpc.server.advice.GrpcAdvice;
import org.springframework.grpc.server.advice.GrpcExceptionHandler;
import pl.kaitoudev.tabkeeper.service.expense.client.exception.GroupServiceUnavailableException;
import pl.kaitoudev.tabkeeper.service.expense.domain.exception.InvalidRequestException;
import pl.kaitoudev.tabkeeper.service.expense.domain.exception.NonexistentGroupException;
import pl.kaitoudev.tabkeeper.shared.security.exception.ForbiddenOperationException;
import pl.kaitoudev.tabkeeper.shared.security.exception.ServiceAuthenticationException;
import pl.kaitoudev.tabkeeper.shared.security.exception.UnauthenticatedCallerException;

@Slf4j
@GrpcAdvice
public class GlobalGrpcExceptionHandler {
  /** Rejects financial access outside the caller's group or actor identity. */
  @GrpcExceptionHandler(ForbiddenOperationException.class)
  public Status handleForbidden(ForbiddenOperationException exception) {
    return Status.PERMISSION_DENIED.withDescription(exception.getMessage());
  }

  /** Rejects financial operations without verified user identity. */
  @GrpcExceptionHandler(UnauthenticatedCallerException.class)
  public Status handleUnauthenticated(UnauthenticatedCallerException exception) {
    return Status.UNAUTHENTICATED.withDescription(exception.getMessage());
  }

  /** Reports internal identity/dependency outages without blaming the authenticated user. */
  @GrpcExceptionHandler({
    ServiceAuthenticationException.class,
    GroupServiceUnavailableException.class
  })
  public Status handleUnavailable(RuntimeException exception) {
    return Status.UNAVAILABLE.withDescription("An internal dependency is unavailable.");
  }

  /** Maps a missing group discovered during authorization to resource absence. */
  @GrpcExceptionHandler(NonexistentGroupException.class)
  public Status handleMissingGroup(NonexistentGroupException exception) {
    return Status.NOT_FOUND.withDescription(exception.getMessage());
  }

  /** Reports malformed request data and domain validation failures as invalid client input. */
  @GrpcExceptionHandler(InvalidRequestException.class)
  public Status handleInvalidRequest(InvalidRequestException ex) {
    log.warn("Invalid request: {}", ex.getMessage());

    return Status.INVALID_ARGUMENT.withDescription(ex.getMessage());
  }

  /** Prevents unexpected failures from exposing implementation details to clients. */
  @GrpcExceptionHandler(Exception.class)
  public Status handleUnexpected(Exception ex) {
    log.error("Unhandled gRPC service exception", ex);

    return Status.INTERNAL.withDescription("An internal service error occurred.");
  }
}
