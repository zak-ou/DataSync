package com.datasync.security.config;

import com.datasync.common.exception.SecurityErrors;
import com.datasync.security.service.CustomUserDetailsService;
import java.util.List;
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
            JwtAuthenticationConverter converter,
            @Value("${datasync.security.cors.allowed-origins:}") List<String> origins) throws Exception {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(origins);
        cors.setAllowedMethods(List.of("GET", "POST", "PATCH"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setAllowCredentials(false);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);

        return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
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
                    a.requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login").permitAll()
                            .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/v1/auth/me", "/api/v1/projects",
                                    "/api/v1/projects/{projectId}", "/api/v1/projects/{projectId}/sync/pull").authenticated()
                            .requestMatchers(HttpMethod.POST, "/api/v1/projects").authenticated()
                            .requestMatchers(HttpMethod.PATCH, "/api/v1/projects/{projectId}").authenticated()
                            .requestMatchers(HttpMethod.PATCH,
                                    "/api/v1/projects/{projectId}/collections/{collectionId}/conflict-strategy").authenticated()
                            .requestMatchers(HttpMethod.GET, "/api/v1/projects/{projectId}/conflicts",
                                    "/api/v1/projects/{projectId}/conflicts/{conflictId}").authenticated()
                            .requestMatchers(HttpMethod.POST, "/api/v1/projects/{projectId}/conflicts/{conflictId}/resolve",
                                    "/api/v1/projects/{projectId}/conflicts/{conflictId}/dismiss").authenticated()
                            .requestMatchers(HttpMethod.GET, "/api/v1/projects/{projectId}/devices",
                                    "/api/v1/projects/{projectId}/devices/{deviceId}").authenticated()
                            .requestMatchers(HttpMethod.POST, "/api/v1/projects/{projectId}/devices").authenticated()
                            .requestMatchers(HttpMethod.PATCH,
                                    "/api/v1/projects/{projectId}/devices/{deviceId}").authenticated()
                            .requestMatchers(HttpMethod.GET, "/api/v1/projects/{projectId}/collections",
                                    "/api/v1/projects/{projectId}/collections/{collectionId}").authenticated()
                            .requestMatchers(HttpMethod.POST, "/api/v1/projects/{projectId}/collections",
                                    "/api/v1/projects/{projectId}/sync/push").authenticated()
                            .requestMatchers(HttpMethod.GET,
                                    "/api/v1/projects/{projectId}/collections/{collectionId}/documents",
                                    "/api/v1/projects/{projectId}/collections/{collectionId}/documents/{documentId}")
                            .authenticated();
                    if (environment.acceptsProfiles(Profiles.of("dev"))) {
                        a.requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs", "/v3/api-docs/**").permitAll();
                    }
                    a.anyRequest().denyAll();
                }).build();
    }
}
