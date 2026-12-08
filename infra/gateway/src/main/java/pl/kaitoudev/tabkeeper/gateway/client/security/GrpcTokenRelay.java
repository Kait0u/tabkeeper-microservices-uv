package pl.kaitoudev.tabkeeper.gateway.client.security;

import io.grpc.stub.AbstractStub;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import pl.kaitoudev.tabkeeper.shared.security.grpc.BearerTokenCallCredentials;

/** Bridges the gateway's verified HTTP identity to per-call gRPC credentials. */
@Component
public class GrpcTokenRelay {
  /** Returns a new stub carrying this caller's token, leaving the shared stub untouched. */
  public <S extends AbstractStub<S>> S authenticated(S stub) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

    if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)
        || !jwtAuthentication.isAuthenticated()) {
      throw new AuthenticationCredentialsNotFoundException(
          "A verified access token is required for this operation.");
    }

    BearerTokenCallCredentials credentials =
        new BearerTokenCallCredentials(jwtAuthentication.getToken().getTokenValue());

    return stub.withCallCredentials(credentials);
  }
}
