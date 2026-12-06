package com.datasync.security.jwt;

import com.datasync.user.enums.UserRole;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {
    private final Instant now = Instant.parse("2026-12-06T12:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final JwtConfig config = new JwtConfig();
    private final JwtProperties properties = new JwtProperties(Base64.getEncoder().encodeToString(new byte[32]),
            "datasync-server", "datasync-platform", Duration.ofMinutes(15));
    private final JwtEncoder encoder = config.jwtEncoder(config.jwtKey(properties));
    private final JwtDecoder decoder = config.jwtDecoder(config.jwtKey(properties), properties, clock);

    @Test
    void issuesExpectedClaimsAndValidSignature() {
        var id = UUID.randomUUID();
        var service = new JwtService(encoder, properties, clock);
        var jwt = decoder.decode(service.issue(id, UserRole.USER));
        assertThat(jwt.getSubject()).isEqualTo(id.toString());
        assertThat(jwt.getClaimAsString("iss")).isEqualTo(properties.issuer());
        assertThat(jwt.getAudience()).containsExactly(properties.audience());
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("USER");
        assertThat(jwt.getIssuedAt()).isEqualTo(now);
        assertThat(jwt.getExpiresAt()).isEqualTo(now.plusSeconds(900));
        assertThat(jwt.getId()).isNotBlank();
        assertThat(service.expiresIn()).isEqualTo(900);
    }

    @Test
    void rejectsExpiredTokensAndInvalidIssuerAudienceAndRole() {
        assertRejected(properties.issuer(), properties.audience(), now.minusSeconds(16), "USER");
        assertRejected("another-issuer", properties.audience(), now.plusSeconds(60), "USER");
        assertRejected(properties.issuer(), "another-audience", now.plusSeconds(60), "USER");
        assertRejected(properties.issuer(), properties.audience(), now.plusSeconds(60), "UNKNOWN");
    }

    @Test
    void rejectsSignatureFromADifferentKey() {
        byte[] alternative = new byte[32];
        alternative[0] = 1;
        var other = new JwtProperties(Base64.getEncoder().encodeToString(alternative),
                properties.issuer(), properties.audience(), properties.accessTokenTtl());
        var token = new JwtService(config.jwtEncoder(config.jwtKey(other)), other, clock)
                .issue(UUID.randomUUID(), UserRole.USER);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void bcryptUsesSaltAndChecksPasswords() {
        var passwords = new BCryptPasswordEncoder(12);
        String password = "test fixture phrase";
        String hash = passwords.encode(password);
        assertThat(hash).isNotEqualTo(password).isNotEqualTo(passwords.encode(password));
        assertThat(passwords.matches(password, hash)).isTrue();
        assertThat(passwords.matches("incorrect", hash)).isFalse();
    }

    private void assertRejected(String issuer, String audience, Instant expiresAt, String role) {
        var claims = JwtClaimsSet.builder().issuer(issuer).audience(List.of(audience))
                .subject(UUID.randomUUID().toString()).id(UUID.randomUUID().toString())
                .claim("roles", List.of(role)).issuedAt(now.minusSeconds(120)).expiresAt(expiresAt).build();
        var token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims));
        assertThatThrownBy(() -> decoder.decode(token.getTokenValue())).isInstanceOf(JwtException.class);
    }
}
