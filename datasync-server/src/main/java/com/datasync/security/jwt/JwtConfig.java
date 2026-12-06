package com.datasync.security.jwt;

import com.datasync.user.enums.UserRole;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {
    private static final Duration CLOCK_SKEW = Duration.ofSeconds(15);

    @Bean
    Clock jwtClock() {
        return Clock.systemUTC();
    }

    @Bean
    SecretKey jwtKey(JwtProperties properties) {
        byte[] key;
        try {
            key = Base64.getDecoder().decode(properties.secret());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("JWT_SECRET must be valid Base64");
        }
        if (key.length < 32) {
            throw new IllegalArgumentException("JWT_SECRET must decode to at least 32 bytes");
        }
        return new SecretKeySpec(key, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key, JwtProperties properties, Clock clock) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        var timestamps = new JwtTimestampValidator(CLOCK_SKEW);
        timestamps.setClock(clock);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamps,
                new JwtIssuerValidator(properties.issuer()),
                jwt -> validClaims(jwt, properties, clock) ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Invalid claims", null))));
        return decoder;
    }

    private boolean validClaims(Jwt jwt, JwtProperties properties, Clock clock) {
        if (jwt.getAudience() == null || !jwt.getAudience().contains(properties.audience())
                || jwt.getIssuedAt() == null || jwt.getExpiresAt() == null
                || !jwt.getExpiresAt().isAfter(jwt.getIssuedAt())
                || jwt.getIssuedAt().isAfter(clock.instant().plus(CLOCK_SKEW))
                || jwt.getId() == null || jwt.getId().isBlank()
                || jwt.getSubject() == null
                || !(jwt.getClaims().get("roles") instanceof List<?> roles) || roles.isEmpty()) {
            return false;
        }
        try {
            String subject = jwt.getSubject();
            return UUID.fromString(subject).toString().equals(subject)
                    && roles.stream().allMatch(role -> role instanceof String value && UserRole.valueOf(value) != null);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
