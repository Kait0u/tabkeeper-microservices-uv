package pl.kaitoudev.tabkeeper.service.group.grpc.config;

import java.util.Map;
import java.util.Set;
import io.grpc.ServerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.grpc.server.GlobalServerInterceptor;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import pl.kaitoudev.tabkeeper.proto.group.v1.GroupServiceGrpc;
import pl.kaitoudev.tabkeeper.shared.security.ServiceIdentities;
import pl.kaitoudev.tabkeeper.shared.security.grpc.GrpcServiceAccessPolicy;
import pl.kaitoudev.tabkeeper.shared.security.JwtVerificationConfig;
import pl.kaitoudev.tabkeeper.shared.security.grpc.GrpcPublicMethods;
import pl.kaitoudev.tabkeeper.shared.security.grpc.JwtServerInterceptor;

/** Activates Group Service authentication and receiver-owned machine grants. */
@Configuration(proxyBeanMethods = false)
@Import(JwtVerificationConfig.class)
public class GrpcAccessPolicyConfig {

  /** Authenticates every application RPC while retaining public diagnostics. */
  @Bean
  @GlobalServerInterceptor
  ServerInterceptor jwtServerInterceptor(JwtDecoder decoder, GrpcServiceAccessPolicy policy) {
    return new JwtServerInterceptor(decoder, GrpcPublicMethods.DIAGNOSTICS, policy);
  }

  /** Allows group snapshots for financial validation and notifications, but no machine writes. */
  @Bean
  GrpcServiceAccessPolicy grpcServiceAccessPolicy() {
    return new GrpcServiceAccessPolicy(
        Map.of(
            GroupServiceGrpc.getGetGroupMethod().getFullMethodName(),
            Set.of(
                ServiceIdentities.EXPENSE_SERVICE,
                ServiceIdentities.NOTIFICATION_SERVICE)));
  }
}
