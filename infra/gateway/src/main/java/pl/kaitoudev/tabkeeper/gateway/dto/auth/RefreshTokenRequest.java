package pl.kaitoudev.tabkeeper.gateway.dto.auth;

import jakarta.validation.constraints.NotBlank;

/**
 * Maps the REST refresh body to the Auth Service's refresh request.
 *
 * @param refreshToken opaque credential to exchange
 */
public record RefreshTokenRequest(@NotBlank String refreshToken) {

  /** Prevents accidental credential disclosure through diagnostic logging. */
  @Override
  public String toString() {
    return "RefreshTokenRequest[credentials=REDACTED]";
  }
}
