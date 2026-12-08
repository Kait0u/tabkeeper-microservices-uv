package pl.kaitoudev.tabkeeper.gateway.config.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import pl.kaitoudev.tabkeeper.shared.security.JwtVerificationConfig;

/** Opts the gateway into shared JWT verification without defining endpoint access rules. */
@Configuration(proxyBeanMethods = false)
@Import(JwtVerificationConfig.class)
public class JwtConfig {}
