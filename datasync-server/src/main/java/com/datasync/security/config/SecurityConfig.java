package com.datasync.security.config;

import com.datasync.common.exception.SecurityErrors;
import com.datasync.security.service.CustomUserDetailsService;
import java.util.List;
import java.time.Clock;
import com.datasync.security.credential.ApplicationCredentialFilter;
import com.datasync.security.credential.CredentialAuthenticationProvider;
import com.datasync.security.credential.SecurityRateLimitFilter;
import com.datasync.observability.security.ScrapeTokenFilter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    AuthenticationManager authenticationManager(CustomUserDetailsService users, PasswordEncoder passwords) {
        var provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(passwords);
        return new ProviderManager(provider);
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        var authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    SecurityFilterChain apiSecurity(HttpSecurity http, SecurityErrors errors, Environment environment,
            JwtAuthenticationConverter converter, CredentialAuthenticationProvider credentials, Clock clock,
            @Value("${datasync.security.rate-limit.per-minute:120}") int rateLimit,
            @Value("${datasync.security.cors.allowed-origins:}") List<String> origins,
            @Value("${datasync.observability.scrape-token:}") String scrapeToken) throws Exception {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(origins);
        cors.setAllowedMethods(List.of("GET", "POST", "PATCH", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-API-Key", "X-Request-ID"));
        cors.setExposedHeaders(List.of("X-Request-ID"));
        cors.setAllowCredentials(false);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);

        if (environment.acceptsProfiles(Profiles.of("prod"))) {
            http.requiresChannel(channel -> channel.anyRequest().requiresSecure());
        }

        return http.addFilterBefore(new ScrapeTokenFilter(scrapeToken), BearerTokenAuthenticationFilter.class)
                .addFilterBefore(new ApplicationCredentialFilter(new ProviderManager(credentials), errors),
                    BearerTokenAuthenticationFilter.class)
                .addFilterBefore(new SecurityRateLimitFilter(clock, rateLimit), ApplicationCredentialFilter.class)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .csrf(AbstractHttpConfigurer::disable)
                .cors(c -> c.configurationSource(source))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(e -> e.authenticationEntryPoint(errors::unauthenticated)
                        .accessDeniedHandler(errors::denied))
                .oauth2ResourceServer(o -> o.authenticationEntryPoint(errors::unauthenticated)
                        .accessDeniedHandler(errors::denied)
                        .jwt(j -> j.jwtAuthenticationConverter(converter)))
                .authorizeHttpRequests(a -> {
                    AuthorizationManager<RequestAuthorizationContext> platform = (authentication, context) ->
                            new AuthorizationDecision(authentication.get() instanceof JwtAuthenticationToken jwt
                                    && jwt.isAuthenticated());
                    a.requestMatchers(HttpMethod.GET, "/api/v1/projects/{projectId}/sync/pull").authenticated()
                            .requestMatchers(HttpMethod.POST, "/api/v1/projects/{projectId}/sync/push",
                                    "/api/v1/projects/{projectId}/devices/{deviceId}/credentials").authenticated()
                            .requestMatchers(HttpMethod.GET, "/api/v1/organizations",
                                    "/api/v1/organizations/{organizationId}",
                                    "/api/v1/organizations/{organizationId}/members",
                                    "/api/v1/organizations/{organizationId}/invitations",
                                    "/api/v1/organizations/{organizationId}/projects",
                                    "/api/v1/organizations/{organizationId}/audit-events",
                                    "/api/v1/projects/{projectId}/api-keys",
                                    "/api/v1/projects/{projectId}/devices/{deviceId}/credentials").access(platform)
                            .requestMatchers(HttpMethod.POST, "/api/v1/organizations",
                                    "/api/v1/organizations/{organizationId}/transfer-ownership",
                                    "/api/v1/organizations/{organizationId}/invitations",
                                    "/api/v1/organizations/{organizationId}/invitations/{invitationId}/revoke",
                                    "/api/v1/organizations/invitations/accept",
                                    "/api/v1/organizations/{organizationId}/projects",
                                    "/api/v1/projects/{projectId}/api-keys",
                                    "/api/v1/projects/{projectId}/api-keys/{keyId}/revoke",
                                    "/api/v1/projects/{projectId}/devices/{deviceId}/credentials/{credentialId}/revoke")
                            .access(platform)
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/organizations/{organizationId}").access(platform)
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/organizations/{organizationId}/members/{memberId}")
                            .access(platform)
                            .requestMatchers(HttpMethod.DELETE, "/api/v1/organizations/{organizationId}/members/{memberId}")
                            .access(platform);
                    a.requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login").permitAll()
                            .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/liveness",
                                    "/actuator/health/readiness", "/actuator/prometheus").permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/v1/auth/me", "/api/v1/projects",
                                    "/api/v1/projects/{projectId}").access(platform)
                            .requestMatchers(HttpMethod.POST, "/api/v1/projects").access(platform)
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/projects/{projectId}").access(platform)
                            .requestMatchers(HttpMethod.PATCH,
                                    "/api/v1/projects/{projectId}/collections/{collectionId}/conflict-strategy").access(platform)
                            .requestMatchers(HttpMethod.GET, "/api/v1/projects/{projectId}/conflicts",
                                    "/api/v1/projects/{projectId}/conflicts/{conflictId}").access(platform)
                            .requestMatchers(HttpMethod.POST, "/api/v1/projects/{projectId}/conflicts/{conflictId}/resolve",
                                    "/api/v1/projects/{projectId}/conflicts/{conflictId}/dismiss").access(platform)
                            .requestMatchers(HttpMethod.GET, "/api/v1/projects/{projectId}/devices",
                                    "/api/v1/projects/{projectId}/devices/{deviceId}").access(platform)
                            .requestMatchers(HttpMethod.POST, "/api/v1/projects/{projectId}/devices").access(platform)
                            .requestMatchers(HttpMethod.PATCH,
                                    "/api/v1/projects/{projectId}/devices/{deviceId}").access(platform)
                            .requestMatchers(HttpMethod.GET, "/api/v1/projects/{projectId}/collections",
                                    "/api/v1/projects/{projectId}/collections/{collectionId}").access(platform)
                            .requestMatchers(HttpMethod.POST, "/api/v1/projects/{projectId}/collections").access(platform)
                            .requestMatchers(HttpMethod.GET,
                                    "/api/v1/projects/{projectId}/collections/{collectionId}/documents",
                                    "/api/v1/projects/{projectId}/collections/{collectionId}/documents/{documentId}")
                            .access(platform);
                    if (environment.acceptsProfiles(Profiles.of("dev"))) {
                        a.requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs", "/v3/api-docs/**").permitAll();
                    }
                    a.anyRequest().denyAll();
                }).build();
    }
}
