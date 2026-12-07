package com.datasync.security.credential;

import com.datasync.audit.SecurityAuditService;
import com.datasync.device.repository.DeviceRepository;
import com.datasync.observability.metrics.AfterCommit;
import com.datasync.observability.metrics.SecurityMetrics;
import com.datasync.project.service.ProjectAccessService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.datasync.security.authorization.AuthorizationService.denied;
import static com.datasync.security.authorization.Permission.*;

@Service
@RequiredArgsConstructor
public class CredentialManagementService {
    private final JdbcClient jdbc;
    private final ProjectAccessService projects;
    private final DeviceRepository devices;
    private final SecurityAuditService audit;
    private final Clock clock;
    private final SecurityMetrics metrics;

    @Value("${datasync.security.credentials.max-validity-days:365}")
    private int maxValidityDays;

    @Transactional
    public Issued createKey(UUID project, String name, Set<String> requested, int days) {
        var actor = projects.requirePermission(project, API_KEY_MANAGE);
        String scopes;
        try {
            scopes = requested.stream().map(CredentialScope::parse).map(CredentialScope::external)
                    .sorted().collect(Collectors.joining(","));
        } catch (IllegalArgumentException ex) {
            throw denied(HttpStatus.BAD_REQUEST, "INVALID_API_KEY_SCOPE");
        }
        UUID id = UUID.randomUUID();
        byte[] secret = CredentialSecret.generate();
        var expires = expiry(days);
        jdbc.sql("""
                insert into api_keys(id, project_id, name, key_hash, scopes, created_by, expires_at)
                values (:id, :project, :name, :hash, :scopes, :actor, :expires)
                """).param("id", id).param("project", project).param("name", name.strip())
                .param("hash", CredentialSecret.hash(secret)).param("scopes", scopes)
                .param("actor", actor.principalId()).param("expires", expires).update();
        audit.record(actor, "API_KEY_CREATED", "API_KEY", id);
        return new Issued(id, CredentialSecret.token("ds_sk_", id, secret), expires.toInstant());
    }

    @Transactional(readOnly = true)
    public List<Key> keys(UUID project, int page, int size) {
        projects.requirePermission(project, API_KEY_READ);
        long offset = SecurityAuditService.paging(page, size).getOffset();
        return jdbc.sql("""
                select id,name,scopes,created_at,expires_at,last_used_at,revoked_at from api_keys where project_id=:project
                order by created_at desc,id desc limit :size offset :offset
                """).param("project", project).param("size", size).param("offset", offset)
                .query((row, index) -> {
                    UUID id = row.getObject("id", UUID.class);
                    return new Key(id, "ds_sk_" + id, row.getString("name"), List.of(row.getString("scopes").split(",")),
                            time(row, "created_at"), time(row, "expires_at"), time(row, "last_used_at"),
                            time(row, "revoked_at"));
                }).list();
    }

    @Transactional
    public void revokeKey(UUID project, UUID id) {
        var actor = projects.requirePermission(project, API_KEY_MANAGE);
        int count = jdbc.sql("update api_keys set revoked_at=now() where id=:id and project_id=:project and revoked_at is null")
                .param("id", id).param("project", project).update();
        if (count == 0 && !jdbc.sql("select exists(select 1 from api_keys where id=:id and project_id=:project)")
                .param("id", id).param("project", project).query(Boolean.class).single()) {
            throw denied(HttpStatus.NOT_FOUND, "API_KEY_NOT_FOUND");
        }
        if (count == 1) {
            audit.record(actor, "API_KEY_REVOKED", "API_KEY", id);
            AfterCommit.run(() -> metrics.credentialRevoked("API_KEY"));
        }
    }

    @Transactional
    public Issued provision(UUID project, UUID device, int days, boolean sharedProjectData) {
        var actor = projects.requirePermission(project, DEVICE_PROVISION);
        if (!sharedProjectData) {
            throw denied(HttpStatus.BAD_REQUEST, "PROJECT_DATA_SHARING_CONFIRMATION_REQUIRED");
        }
        requireDevice(project, device);
        UUID id = UUID.randomUUID();
        byte[] secret = CredentialSecret.generate();
        var expires = expiry(days);
        jdbc.sql("""
                insert into device_credentials(id, device_id, project_id, credential_hash, expires_at)
                values (:id, :device, :project, :hash, :expires)
                """).param("id", id).param("device", device).param("project", project)
                .param("hash", CredentialSecret.hash(secret)).param("expires", expires).update();
        audit.record(actor, "DEVICE_PROVISIONED", "DEVICE_CREDENTIAL", id);
        return new Issued(id, CredentialSecret.token("ds_dc_", id, secret), expires.toInstant());
    }

    @Transactional(readOnly = true)
    public List<DeviceCredential> deviceCredentials(UUID project, UUID device, int page, int size) {
        projects.requirePermission(project, DEVICE_MANAGE);
        requireDevice(project, device);
        long offset = SecurityAuditService.paging(page, size).getOffset();
        return jdbc.sql("""
                select id,created_at,expires_at,revoked_at from device_credentials
                where project_id=:project and device_id=:device order by created_at desc,id desc limit :size offset :offset
                """).param("project", project).param("device", device).param("size", size).param("offset", offset)
                .query((row, index) -> new DeviceCredential(row.getObject("id", UUID.class),
                        time(row, "created_at"), time(row, "expires_at"), time(row, "revoked_at"))).list();
    }

    @Transactional
    public void revokeDevice(UUID project, UUID device, UUID id) {
        var actor = projects.requirePermission(project, DEVICE_MANAGE);
        int count = jdbc.sql("""
                update device_credentials set revoked_at=now()
                where id=:id and project_id=:project and device_id=:device and revoked_at is null
                """).param("id", id).param("project", project).param("device", device).update();
        if (count == 0 && !jdbc.sql("""
                select exists(select 1 from device_credentials where id=:id and project_id=:project and device_id=:device)
                """).param("id", id).param("project", project).param("device", device).query(Boolean.class).single()) {
            throw denied(HttpStatus.NOT_FOUND, "DEVICE_CREDENTIAL_NOT_FOUND");
        }
        if (count == 1) {
            audit.record(actor, "DEVICE_CREDENTIAL_REVOKED", "DEVICE_CREDENTIAL", id);
            AfterCommit.run(() -> metrics.credentialRevoked("DEVICE_CREDENTIAL"));
        }
    }

    private void requireDevice(UUID project, UUID device) {
        if (!devices.existsByIdAndProjectId(device, project)) {
            throw denied(HttpStatus.NOT_FOUND, "DEVICE_NOT_FOUND");
        }
    }

    private OffsetDateTime expiry(int days) {
        if (days < 1 || days > maxValidityDays) {
            throw denied(HttpStatus.BAD_REQUEST, "INVALID_CREDENTIAL_EXPIRY");
        }
        return clock.instant().plus(days, ChronoUnit.DAYS).atOffset(ZoneOffset.UTC);
    }

    private static Instant time(ResultSet row, String column) throws SQLException {
        var value = row.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    public record Issued(UUID id, String secret, Instant expiresAt) {}
    public record Key(UUID id, String keyPrefix, String name, List<String> scopes, Instant createdAt, Instant expiresAt,
            Instant lastUsedAt, Instant revokedAt) {}
    public record DeviceCredential(UUID id, Instant createdAt, Instant expiresAt, Instant revokedAt) {}
}
