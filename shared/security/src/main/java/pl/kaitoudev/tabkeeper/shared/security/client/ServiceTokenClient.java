package pl.kaitoudev.tabkeeper.shared.security.client;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import pl.kaitoudev.tabkeeper.proto.auth.v1.AuthServiceGrpc;
import pl.kaitoudev.tabkeeper.proto.auth.v1.ServiceCredentialsRequest;
import pl.kaitoudev.tabkeeper.proto.auth.v1.ServiceTokenResponse;
import pl.kaitoudev.tabkeeper.shared.security.exception.ServiceAuthenticationException;
import pl.kaitoudev.tabkeeper.shared.security.grpc.BearerTokenCallCredentials;

/**
 * Obtains and caches short-lived machine tokens without retaining a second business RPC channel.
 */
@Slf4j
public final class ServiceTokenClient {
  /** Eureka identity of the token issuer. */
  private static final String AUTH_SERVICE_ID = "tabkeeper-user-service";

  /** Existing discovery metadata identifying gRPC ports. */
  private static final String GRPC_PORT_METADATA = "gRPC_port";

  /** Deadline for obtaining credentials, independent of downstream business RPC deadlines. */
  private static final Duration AUTH_TIMEOUT = Duration.ofSeconds(3);

  private final ServiceClientProperties properties;
  private final DiscoveryClient discoveryClient;
  private final Clock clock;
  private String accessToken;
  private Instant expiresAt;

  /** Supplies discovery and a replaceable clock without connecting during startup. */
  public ServiceTokenClient(
      ServiceClientProperties properties, DiscoveryClient discoveryClient, Clock clock) {
    this.properties = properties;
    this.discoveryClient = discoveryClient;
    this.clock = clock;
  }

  /**
   * Serializes renewal and returns credentials for one call, never retrying the business operation.
   */
  public synchronized BearerTokenCallCredentials credentials() {
    Instant now = clock.instant();

    if (accessToken != null && now.plus(properties.renewalMargin()).isBefore(expiresAt)) {
      return new BearerTokenCallCredentials(accessToken);
    }

    try {
      renew();
    } catch (StatusRuntimeException exception) {
      Status.Code code = exception.getStatus().getCode();
      boolean transientFailure =
          code == Status.Code.UNAVAILABLE || code == Status.Code.DEADLINE_EXCEEDED;

      if (!transientFailure || accessToken == null || !clock.instant().isBefore(expiresAt)) {
        throw new ServiceAuthenticationException();
      }
    } catch (ServiceAuthenticationException exception) {
      if (accessToken == null || !clock.instant().isBefore(expiresAt)) {
        throw exception;
      }
    }

    return new BearerTokenCallCredentials(accessToken);
  }

  /** Uses a short-lived issuer channel only when renewal is necessary. */
  private void renew() {
    if (properties.secret() == null || properties.secret().isBlank()) {
      throw new ServiceAuthenticationException();
    }

    List<ServiceInstance> instances = discoveryClient.getInstances(AUTH_SERVICE_ID);
    if (instances.isEmpty()) {
      throw new ServiceAuthenticationException();
    }

    ServiceInstance issuer = instances.getFirst();
    String port = issuer.getMetadata().get(GRPC_PORT_METADATA);
    if (port == null) {
      throw new ServiceAuthenticationException();
    }

    ManagedChannel channel;
    try {
      channel =
          ManagedChannelBuilder.forAddress(issuer.getHost(), Integer.parseInt(port))
              .usePlaintext()
              .build();
    } catch (IllegalArgumentException exception) {
      throw new ServiceAuthenticationException();
    }

    try {
      ServiceCredentialsRequest request =
          ServiceCredentialsRequest.newBuilder()
              .setClientId(properties.id())
              .setClientSecret(properties.secret())
              .build();
      ServiceTokenResponse response =
          AuthServiceGrpc.newBlockingStub(channel)
              .withDeadlineAfter(AUTH_TIMEOUT)
              .authenticateService(request);
      Instant expiry =
          Instant.ofEpochSecond(
              response.getExpiresAt().getSeconds(), response.getExpiresAt().getNanos());

      if (response.getAccessToken().isBlank() || !clock.instant().isBefore(expiry)) {
        throw new ServiceAuthenticationException();
      }

      accessToken = response.getAccessToken();
      expiresAt = expiry;

      log.info(
          "Obtained new service access token: clientId={}, expiresAt={}",
          properties.id(),
          expiresAt);
    } finally {
      channel.shutdownNow();
    }
  }
}
