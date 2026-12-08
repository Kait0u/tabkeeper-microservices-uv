package pl.kaitoudev.tabkeeper.gateway.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Maps the REST login body to the Auth Service's email/password request.
 *
 * @param email account email
 * @param password account password
 */
public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {

  /** Prevents accidental credential disclosure through diagnostic logging. */
  @Override
  public String toString() {
    return "LoginRequest[credentials=REDACTED]";
  }
}
