package pl.kaitoudev.tabkeeper.shared.security;

/** Defines the principal-type claim shared by token issuers and authentication boundaries. */
public final class JwtPrincipalClaims {
  /** Claim distinguishing a human user from a machine identity. */
  public static final String PRINCIPAL_TYPE = "principal_type";

  /** Principal type issued after user login. */
  public static final String USER = "user";

  /** Principal type issued after machine-credential verification. */
  public static final String SERVICE = "service";

  /** Prevents construction of this constants class. */
  private JwtPrincipalClaims() {}
}
