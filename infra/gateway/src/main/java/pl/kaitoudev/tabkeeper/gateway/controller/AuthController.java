package pl.kaitoudev.tabkeeper.gateway.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pl.kaitoudev.tabkeeper.gateway.client.AuthGrpcClient;
import pl.kaitoudev.tabkeeper.gateway.domain.auth.AuthTokenDetails;
import pl.kaitoudev.tabkeeper.gateway.dto.auth.AuthTokenResponse;
import pl.kaitoudev.tabkeeper.gateway.dto.auth.LoginRequest;
import pl.kaitoudev.tabkeeper.gateway.dto.auth.LogoutRequest;
import pl.kaitoudev.tabkeeper.gateway.dto.auth.RefreshTokenRequest;

/** Maps HTTP authentication operations to the User Service's Auth RPCs. */
@Tag(name = "Authentication")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {
  /** Prevents caches from retaining authentication responses. */
  private static final CacheControl CREDENTIAL_CACHE_CONTROL = CacheControl.noStore();

  private final AuthGrpcClient authGrpcClient;

  /** Returns the credentials issued by Auth Service after a successful login. */
  @PostMapping("/login")
  public ResponseEntity<AuthTokenResponse> login(@Valid @RequestBody LoginRequest request) {
    AuthTokenDetails tokens = authGrpcClient.login(request.email(), request.password());

    AuthTokenResponse response = toResponse(tokens);

    return ResponseEntity.ok().cacheControl(CREDENTIAL_CACHE_CONTROL).body(response);
  }

  /** Returns the replacement credentials issued by Auth Service during rotation. */
  @PostMapping("/refresh")
  public ResponseEntity<AuthTokenResponse> refresh(
      @Valid @RequestBody RefreshTokenRequest request) {
    AuthTokenDetails tokens = authGrpcClient.refresh(request.refreshToken());

    AuthTokenResponse response = toResponse(tokens);

    return ResponseEntity.ok().cacheControl(CREDENTIAL_CACHE_CONTROL).body(response);
  }

  /** Maps Auth Service's empty logout response to HTTP no-content success. */
  @PostMapping("/logout")
  public ResponseEntity<Void> logout(@Valid @RequestBody LogoutRequest request) {
    authGrpcClient.logout(request.refreshToken());

    return ResponseEntity.noContent().cacheControl(CREDENTIAL_CACHE_CONTROL).build();
  }

  /** Preserves the token fields returned by Auth Service without applying auth business logic. */
  private AuthTokenResponse toResponse(AuthTokenDetails tokens) {
    return AuthTokenResponse.builder()
        .accessToken(tokens.accessToken())
        .tokenType(tokens.tokenType())
        .accessExpiresAt(tokens.accessExpiresAt())
        .refreshToken(tokens.refreshToken())
        .refreshExpiresAt(tokens.refreshExpiresAt())
        .build();
  }
}
