package pl.kaitoudev.tabkeeper.shared.security.grpc;

import java.util.Set;

/** Exact diagnostic RPC exceptions selected for this application's local deployment. */
public final class GrpcPublicMethods {
  /** Health and reflection remain public; application RPCs are never covered by wildcards. */
  public static final Set<String> DIAGNOSTICS =
      Set.of(
          "grpc.health.v1.Health/Check",
          "grpc.health.v1.Health/Watch",
          "grpc.health.v1.Health/List",
          "grpc.reflection.v1.ServerReflection/ServerReflectionInfo",
          "grpc.reflection.v1alpha.ServerReflection/ServerReflectionInfo");

  /** Prevents construction of this constants class. */
  private GrpcPublicMethods() {}
}
