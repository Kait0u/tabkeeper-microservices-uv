package pl.kaitoudev.tabkeeper.gateway.dto.auth;

import jakarta.validation.constraints.NotBlank;

/**
 * Maps the REST logout body to the Auth Service's logout request.
 *
 * @param refreshToken credential identifying the session to revoke
 */
public record LogoutRequest(@NotBlank String refreshToken) {

  /** Prevents accidental credential disclosure through diagnostic logging. */
  @Override
  public String toString() {
    return "LogoutRequest[credentials=REDACTED]";
  }
}
