package pl.kaitoudev.tabkeeper.gateway.config.security;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/** Defines gateway HTTP access rules; business authorization remains in the owning services. */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {
  /** Operations that establish or manage credentials without requiring an access JWT. */
  private static final String[] PUBLIC_AUTH_PATHS = {
    "/api/v1/users", "/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/logout"
  };

  /** Public documentation and basic diagnostics; health details are hidden by configuration. */
  private static final String[] PUBLIC_READ_PATHS = {
    "/",
    "/swagger-ui.html",
    "/swagger-ui/**",
    "/v3/api-docs",
    "/v3/api-docs/**",
    "/v3/api-docs.yaml",
    "/actuator/health",
    "/actuator/health/**"
  };

  /**
   * Requires verified bearer tokens except for explicitly public methods and paths.
   *
   * <p>CSRF protection is disabled because authentication uses an explicit bearer header, not
   * browser-supplied session cookies. Login forms, HTTP Basic, framework logout, request caching,
   * and session-based authentication are disabled.
   */
  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .requestCache(AbstractHttpConfigurer::disable)
        .sessionManagement(
            sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

    http.authorizeHttpRequests(
        requests ->
            requests
                .dispatcherTypeMatchers(DispatcherType.ERROR)
                .permitAll()
                .requestMatchers(HttpMethod.POST, PUBLIC_AUTH_PATHS)
                .permitAll()
                .requestMatchers(HttpMethod.GET, PUBLIC_READ_PATHS)
                .permitAll()
                .anyRequest()
                .authenticated());

    http.oauth2ResourceServer(resourceServer -> resourceServer.jwt(Customizer.withDefaults()));

    return http.build();
  }
}
