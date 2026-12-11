package pl.kaitoudev.tabkeeper.service.user.grpc.config;

import io.grpc.ServerInterceptor;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.grpc.server.GlobalServerInterceptor;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import pl.kaitoudev.tabkeeper.proto.auth.v1.AuthServiceGrpc;
import pl.kaitoudev.tabkeeper.proto.user.v1.UserServiceGrpc;
import pl.kaitoudev.tabkeeper.shared.security.JwtVerificationConfig;
import pl.kaitoudev.tabkeeper.shared.security.ServiceIdentities;
import pl.kaitoudev.tabkeeper.shared.security.grpc.GrpcPublicMethods;
import pl.kaitoudev.tabkeeper.shared.security.grpc.GrpcServiceAccessPolicy;
import pl.kaitoudev.tabkeeper.shared.security.grpc.JwtServerInterceptor;

/** Activates User Service authentication and receiver-owned machine grants. */
@Configuration(proxyBeanMethods = false)
@Import(JwtVerificationConfig.class)
public class GrpcAccessPolicyConfig {

  /** Auth operations authenticate their own credentials rather than requiring an access JWT. */
  @Bean
  @GlobalServerInterceptor
  ServerInterceptor jwtServerInterceptor(JwtDecoder decoder, GrpcServiceAccessPolicy policy) {
    Set<String> anonymous = new HashSet<>(GrpcPublicMethods.DIAGNOSTICS);
    anonymous.add(UserServiceGrpc.getCreateUserMethod().getFullMethodName());
    anonymous.add(AuthServiceGrpc.getLoginMethod().getFullMethodName());
    anonymous.add(AuthServiceGrpc.getRefreshMethod().getFullMethodName());
    anonymous.add(AuthServiceGrpc.getLogoutMethod().getFullMethodName());
    anonymous.add(AuthServiceGrpc.getAuthenticateServiceMethod().getFullMethodName());

    return new JwtServerInterceptor(decoder, anonymous, policy);
  }

  /**
   * Allows Notification Service to resolve contacts; all other protected machine calls are denied.
   */
  @Bean
  GrpcServiceAccessPolicy grpcServiceAccessPolicy() {
    return new GrpcServiceAccessPolicy(
        Map.of(
            UserServiceGrpc.getGetUserMethod().getFullMethodName(),
            Set.of(ServiceIdentities.NOTIFICATION_SERVICE)));
  }
}
