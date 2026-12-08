package pl.kaitoudev.tabkeeper.shared.security.grpc;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Immutable, receiver-owned grants from exact RPC method names to permitted service identities. */
public final class GrpcServiceAccessPolicy {
  private final Map<String, Set<String>> allowedServicesByMethod;

  /** Copies the supplied grants; methods and identities absent from the policy are denied. */
  public GrpcServiceAccessPolicy(Map<String, Set<String>> allowedServicesByMethod) {
    Map<String, Set<String>> grants = new HashMap<>();
    allowedServicesByMethod.forEach(
        (method, services) -> grants.put(method, Set.copyOf(services)));

    this.allowedServicesByMethod = Map.copyOf(grants);
  }

  /** Checks one service grant without granting user access or applying resource membership rules. */
  public boolean isAllowed(String fullMethodName, String serviceId) {
    return allowedServicesByMethod.getOrDefault(fullMethodName, Set.of()).contains(serviceId);
  }
}
