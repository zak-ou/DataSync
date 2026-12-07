package com.datasync.security.credential;

import com.datasync.observability.metrics.SecurityMetrics;
import com.datasync.security.authorization.Permission;
import com.datasync.security.tenant.TenantContext;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import static com.datasync.security.authorization.Permission.*;
import static com.datasync.security.tenant.TenantContext.PrincipalType.*;

@Component
@RequiredArgsConstructor
public class CredentialAuthenticationProvider implements AuthenticationProvider {
    private final JdbcClient jdbc;
    private final Clock clock;
    private final SecurityMetrics metrics;

    @Override
    public Authentication authenticate(Authentication authentication) {
        var token = (PresentedCredential) authentication;
        try {
            var authenticated = authenticateCredential(token);
            metrics.authentication(token.device() ? "DEVICE" : "SERVICE_ACCOUNT", true);
            return authenticated;
        } catch (org.springframework.security.core.AuthenticationException failure) {
            metrics.authentication(token.device() ? "DEVICE" : "SERVICE_ACCOUNT", false);
            throw failure;
        }
    }

    private Authentication authenticateCredential(PresentedCredential token) {
        String prefix = token.device() ? "ds_dc_" : "ds_sk_";
        String value = (String) token.getCredentials();
        if (value.length() != prefix.length() + 36 + 1 + 43 || !value.startsWith(prefix)
                || value.charAt(prefix.length() + 36) != '.') {
            throw invalid();
        }
        UUID id;
        byte[] secret;
        try {
            id = UUID.fromString(value.substring(prefix.length(), prefix.length() + 36));
            secret = Base64.getUrlDecoder().decode(value.substring(prefix.length() + 37));
        } catch (IllegalArgumentException ex) {
            throw invalid();
        }
        if (!CredentialSecret.token(prefix, id, secret).equals(value)) {
            throw invalid();
        }
        String select = token.device()
                ? "select c.credential_hash as hash, c.device_id, null as scopes, p.organization_id, c.project_id, c.expires_at "
                    + "from device_credentials c "
                : "select c.key_hash as hash, null::uuid as device_id, c.scopes, p.organization_id, c.project_id, c.expires_at "
                    + "from api_keys c ";
        var credential = jdbc.sql(select + """
                join projects p on p.id=c.project_id join organizations o on o.id=p.organization_id
                where c.id=:id and c.revoked_at is null and o.status='ACTIVE'
                """).param("id", id).query((row, index) -> new Stored(row.getBytes("hash"),
                        row.getObject("device_id", UUID.class), row.getString("scopes"),
                        row.getObject("organization_id", UUID.class), row.getObject("project_id", UUID.class),
                        row.getObject("expires_at", OffsetDateTime.class))).optional().orElseThrow(this::invalid);
        if (!MessageDigest.isEqual(credential.hash(), CredentialSecret.hash(secret))
                || !credential.expiresAt().toInstant().isAfter(clock.instant())) {
            throw invalid();
        }
        if (!token.device()) {
            int updated = jdbc.sql("""
                    update api_keys set last_used_at=now() where id=:id and revoked_at is null and expires_at > now()
                    """).param("id", id).update();
            if (updated != 1) {
                throw invalid();
            }
        }
        var permissions = token.device() ? Set.of(SYNC_PUSH, SYNC_PULL) : Arrays.stream(credential.scopes().split(","))
                .map(CredentialScope::parse).map(CredentialScope::permission).collect(Collectors.toUnmodifiableSet());
        var principal = new TenantContext(credential.organization(), credential.project(), credential.device(),
                id, token.device() ? DEVICE : SERVICE_ACCOUNT, null, permissions);
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, Set.of());
    }

    private BadCredentialsException invalid() {
        return new BadCredentialsException("Invalid application credential");
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return PresentedCredential.class == authentication;
    }

    private record Stored(byte[] hash, UUID device, String scopes, UUID organization, UUID project,
            OffsetDateTime expiresAt) {}

    public static final class PresentedCredential extends UsernamePasswordAuthenticationToken {
        private final boolean device;

        public PresentedCredential(String secret, boolean device) {
            super(null, secret);
            this.device = device;
        }

        public boolean device() {
            return device;
        }
    }
}
