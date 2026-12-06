package com.datasync.security.jwt;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("datasync.security.jwt")
public record JwtProperties(String secret, String issuer, String audience, Duration accessTokenTtl) {
    public JwtProperties {
        if (secret == null || secret.isBlank() || issuer == null || issuer.isBlank()
                || audience == null || audience.isBlank() || accessTokenTtl == null
                || accessTokenTtl.compareTo(Duration.ofSeconds(1)) < 0
                || accessTokenTtl.getNano() != 0) {
            throw new IllegalArgumentException("Invalid JWT configuration");
        }
    }

    @Override
    public String toString() {
        return "JwtProperties[redacted]";
    }
}
