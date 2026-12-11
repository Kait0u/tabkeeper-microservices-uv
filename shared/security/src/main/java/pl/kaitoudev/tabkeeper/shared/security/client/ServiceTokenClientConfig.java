package pl.kaitoudev.tabkeeper.shared.security.client;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Explicit opt-in for background/internal machine authentication, without requiring a signing key.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ServiceClientProperties.class)
public class ServiceTokenClientConfig {
  /**
   * Supplies lazy token acquisition so application startup does not depend on issuer availability.
   */
  @Bean
  ServiceTokenClient serviceTokenClient(
      ServiceClientProperties properties, DiscoveryClient discoveryClient) {
    return new ServiceTokenClient(properties, discoveryClient, Clock.systemUTC());
  }
}
