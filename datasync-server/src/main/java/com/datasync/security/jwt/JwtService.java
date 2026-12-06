package com.datasync.security.jwt;

import com.datasync.user.enums.UserRole;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final JwtEncoder encoder;
    private final JwtProperties properties;
    private final Clock clock;

    public JwtService(JwtEncoder encoder, JwtProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    public String issue(UUID userId, UserRole role) {
        Instant now = clock.instant();
        var claims = JwtClaimsSet.builder().issuer(properties.issuer()).subject(userId.toString())
                .audience(List.of(properties.audience())).claim("roles", List.of(role.name()))
                .issuedAt(now).expiresAt(now.plus(properties.accessTokenTtl()))
                .id(UUID.randomUUID().toString()).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    public long expiresIn() {
        return properties.accessTokenTtl().toSeconds();
    }
}
