package pl.kaitoudev.tabkeeper.shared.security.grpc;

import io.grpc.CallCredentials;
import io.grpc.Metadata;
import java.util.Objects;
import java.util.concurrent.Executor;

/** Attaches a captured bearer token to an individual RPC without changing shared channel state. */
public final class BearerTokenCallCredentials extends CallCredentials {
  /** Standard gRPC metadata name for bearer authentication. */
  private static final Metadata.Key<String> AUTHORIZATION_KEY =
      Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

  /** Authorization scheme prefix expected by token-verifying servers. */
  private static final String BEARER_PREFIX = "Bearer ";

  private final String accessToken;

  /** Captures the already-verified caller token; never obtains identity from untrusted headers. */
  public BearerTokenCallCredentials(String accessToken) {
    this.accessToken = Objects.requireNonNull(accessToken);
  }

  /** Supplies fresh metadata for this call; no blocking work or executor dispatch is necessary. */
  @Override
  public void applyRequestMetadata(
      RequestInfo requestInfo, Executor appExecutor, MetadataApplier applier) {
    Metadata metadata = new Metadata();
    metadata.put(AUTHORIZATION_KEY, BEARER_PREFIX + accessToken);

    applier.apply(metadata);
  }
}
