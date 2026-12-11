package pl.kaitoudev.tabkeeper.service.expense.grpc.config;

import io.grpc.ServerInterceptor;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.grpc.server.GlobalServerInterceptor;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import pl.kaitoudev.tabkeeper.shared.security.JwtVerificationConfig;
import pl.kaitoudev.tabkeeper.shared.security.client.ServiceTokenClientConfig;
import pl.kaitoudev.tabkeeper.shared.security.grpc.GrpcPublicMethods;
import pl.kaitoudev.tabkeeper.shared.security.grpc.GrpcServiceAccessPolicy;
import pl.kaitoudev.tabkeeper.shared.security.grpc.JwtServerInterceptor;

/**
 * Secures incoming financial RPCs and authenticates outbound group snapshots as Expense Service.
 */
@Configuration(proxyBeanMethods = false)
@Import({JwtVerificationConfig.class, ServiceTokenClientConfig.class})
public class GrpcAuthenticationConfig {
  /** No machine identity is allowed to perform financial reads or writes. */
  @Bean
  @GlobalServerInterceptor
  ServerInterceptor jwtServerInterceptor(JwtDecoder decoder) {
    return new JwtServerInterceptor(
        decoder, GrpcPublicMethods.DIAGNOSTICS, new GrpcServiceAccessPolicy(Map.of()));
  }
}
