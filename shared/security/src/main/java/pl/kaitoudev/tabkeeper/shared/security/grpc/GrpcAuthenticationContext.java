package pl.kaitoudev.tabkeeper.shared.security.grpc;

import io.grpc.Context;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;
import pl.kaitoudev.tabkeeper.shared.security.JwtPrincipalClaims;
import pl.kaitoudev.tabkeeper.shared.security.exception.ForbiddenOperationException;
import pl.kaitoudev.tabkeeper.shared.security.exception.UnauthenticatedCallerException;

/** Provides access to the verified JWT associated with the current incoming gRPC call. */
public final class GrpcAuthenticationContext {
  /** Per-call identity populated only after server-side token verification. */
  static final Context.Key<Jwt> JWT = Context.key("tabkeeper-authenticated-jwt");

  /** Prevents construction of this context accessor. */
  private GrpcAuthenticationContext() {}

  /** Returns the current verified JWT, or empty for an anonymous call or outside an RPC. */
  public static Optional<Jwt> currentJwt() {
    return Optional.ofNullable(JWT.get());
  }

  /** Requires verified identity before making authorization decisions. */
  public static Jwt requireJwt() {
    return currentJwt().orElseThrow(UnauthenticatedCallerException::new);
  }

  /** Identifies machine calls; their RPC access has already been checked by the interceptor. */
  public static boolean isService() {
    return JwtPrincipalClaims.SERVICE.equals(
        requireJwt().getClaims().get(JwtPrincipalClaims.PRINCIPAL_TYPE));
  }

  /** Returns a human caller ID, never treating a machine subject as a user. */
  public static UUID requireUserId() {
    Jwt jwt = requireJwt();

    if (!JwtPrincipalClaims.USER.equals(jwt.getClaims().get(JwtPrincipalClaims.PRINCIPAL_TYPE))) {
      throw new ForbiddenOperationException();
    }

    try {
      return UUID.fromString(jwt.getSubject());
    } catch (IllegalArgumentException exception) {
      throw new UnauthenticatedCallerException();
    }
  }

  /** Rejects request-supplied actor IDs that do not match the authenticated human. */
  public static void requireSameUser(UUID userId) {
    if (!requireUserId().equals(userId)) {
      throw new ForbiddenOperationException();
    }
  }
}
