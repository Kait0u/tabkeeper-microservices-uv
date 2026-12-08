package pl.kaitoudev.tabkeeper.service.notification.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import pl.kaitoudev.tabkeeper.shared.security.client.ServiceTokenClientConfig;

/** Authenticates background lookups without retaining users' access tokens in events. */
@Configuration(proxyBeanMethods = false)
@Import(ServiceTokenClientConfig.class)
public class ServiceAuthenticationConfig {}
