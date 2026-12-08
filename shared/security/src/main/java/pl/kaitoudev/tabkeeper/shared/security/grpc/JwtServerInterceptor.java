package pl.kaitoudev.tabkeeper.shared.security.grpc;

import io.grpc.Context;
import io.grpc.Contexts;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import java.util.Iterator;
import java.util.Set;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import pl.kaitoudev.tabkeeper.shared.security.JwtPrincipalClaims;

/** Authenticates incoming RPCs and restricts service identities without applying user permissions. */
public final class JwtServerInterceptor implements ServerInterceptor {
  /** Standard metadata field used by the outgoing bearer-token credentials. */
  private static final Metadata.Key<String> AUTHORIZATION_KEY =
      Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

  /** Authorization scheme prefix; scheme matching is case-insensitive. */
  private static final String BEARER_PREFIX = "Bearer ";

  /** Uniform failure message that reveals no token contents or validation details. */
  private static final String AUTHENTICATION_REQUIRED = "A valid access token is required.";

  /** Uniform denial message for service identities without an explicit method grant. */
  private static final String SERVICE_ACCESS_DENIED = "This service cannot call the requested RPC.";

  private final JwtDecoder jwtDecoder;
  private final Set<String> anonymousMethods;
  private final GrpcServiceAccessPolicy serviceAccessPolicy;

  /**
   * Configures verification and the owning service's exact anonymous RPC allowlist.
   *
   * @param jwtDecoder shared signature and claim verifier
    * @param anonymousMethods full gRPC method names, not service-wide wildcards
   * @param serviceAccessPolicy receiver-owned grants for authenticated machine identities
   */
  public JwtServerInterceptor(
      JwtDecoder jwtDecoder,
      Set<String> anonymousMethods,
      GrpcServiceAccessPolicy serviceAccessPolicy) {
    this.jwtDecoder = jwtDecoder;
    this.anonymousMethods = Set.copyOf(anonymousMethods);
    this.serviceAccessPolicy = serviceAccessPolicy;
  }

  /** Verifies protected calls before invoking the service and scopes identity to their lifecycle. */
  @Override
  public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
      ServerCall<ReqT, RespT> call,
      Metadata headers,
      ServerCallHandler<ReqT, RespT> next) {
    String methodName = call.getMethodDescriptor().getFullMethodName();

    if (anonymousMethods.contains(methodName)) {
      Context anonymousContext = Context.current().withValue(GrpcAuthenticationContext.JWT, null);

      return Contexts.interceptCall(anonymousContext, call, headers, next);
    }

    Jwt jwt;
    try {
      jwt = jwtDecoder.decode(accessToken(headers));

      if (jwt.getSubject() == null || jwt.getSubject().isBlank()) {
        return reject(call);
      }
    } catch (JwtException exception) {
      return reject(call);
    }

    Object principalType = jwt.getClaims().get(JwtPrincipalClaims.PRINCIPAL_TYPE);

    if (!JwtPrincipalClaims.USER.equals(principalType)
        && !JwtPrincipalClaims.SERVICE.equals(principalType)) {
      return reject(call);
    }

    if (JwtPrincipalClaims.SERVICE.equals(principalType)
        && !serviceAccessPolicy.isAllowed(methodName, jwt.getSubject())) {
      call.close(
          Status.PERMISSION_DENIED.withDescription(SERVICE_ACCESS_DENIED), new Metadata());

      return new ServerCall.Listener<>() {};
    }

    Context authenticatedContext = Context.current().withValue(GrpcAuthenticationContext.JWT, jwt);

    return Contexts.interceptCall(authenticatedContext, call, headers, next);
  }

  /** Extracts one nonempty bearer credential and rejects ambiguous duplicate authorization fields. */
  private String accessToken(Metadata headers) {
    Iterable<String> values = headers.getAll(AUTHORIZATION_KEY);

    if (values == null) {
      throw new BadJwtException(AUTHENTICATION_REQUIRED);
    }

    Iterator<String> authorizationValues = values.iterator();

    if (!authorizationValues.hasNext()) {
      throw new BadJwtException(AUTHENTICATION_REQUIRED);
    }

    String authorization = authorizationValues.next();

    if (authorizationValues.hasNext()
        || !authorization.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
      throw new BadJwtException(AUTHENTICATION_REQUIRED);
    }

    String token = authorization.substring(BEARER_PREFIX.length());

    if (token.isBlank()) {
      throw new BadJwtException(AUTHENTICATION_REQUIRED);
    }

    return token;
  }

  /** Closes an unauthenticated call before any business method executes. */
  private <ReqT, RespT> ServerCall.Listener<ReqT> reject(ServerCall<ReqT, RespT> call) {
    call.close(
        Status.UNAUTHENTICATED.withDescription(AUTHENTICATION_REQUIRED), new Metadata());

    return new ServerCall.Listener<>() {};
  }
}
