package pl.kaitoudev.tabkeeper.shared.security.exception;

/** Rejects operations invoked without the required verified caller identity. */
public class UnauthenticatedCallerException extends RuntimeException {
  /** Creates a generic identity failure. */
  public UnauthenticatedCallerException() {
    super("Verified authentication is required.");
  }
}
