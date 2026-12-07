package com.datasync.organization;

import com.datasync.audit.SecurityAuditService;
import com.datasync.common.response.PageResponse;
import com.datasync.security.authorization.AuthorizationService;
import com.datasync.security.credential.CredentialSecret;
import com.datasync.security.service.CurrentUserService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.datasync.audit.SecurityAuditService.paging;
import static com.datasync.security.authorization.AuthorizationService.denied;
import static com.datasync.security.authorization.Permission.MEMBER_INVITE;

@Service
@RequiredArgsConstructor
public class InvitationService {
    private final JdbcClient jdbc;
    private final OrganizationService organizations;
    private final AuthorizationService authorization;
    private final CurrentUserService users;
    private final SecurityAuditService audit;
    private final InvitationDelivery delivery;
    private final Clock clock;

    @Transactional
    public Issued invite(UUID organization, String email, OrganizationRole role) {
        var actor = organizations.lockFor(organization, MEMBER_INVITE);
        OrganizationService.requireManageable(actor.role(), role);
        UUID id = UUID.randomUUID();
        byte[] secret = CredentialSecret.generate();
        String normalizedEmail = email.strip().toLowerCase(Locale.ROOT);
        var expires = clock.instant().plusSeconds(172800).atOffset(ZoneOffset.UTC);
        jdbc.sql("""
                insert into organization_invitations(id, organization_id, email, role, token_hash, invited_by, expires_at)
                values (:id, :organization, :email, :role, :hash, :actor, :expires)
                """).param("id", id).param("organization", organization).param("email", normalizedEmail)
                .param("role", role.name()).param("hash", CredentialSecret.hash(secret))
                .param("actor", actor.principalId()).param("expires", expires).update();
        audit.record(actor, "MEMBER_INVITED", "INVITATION", id);
        return new Issued(get(organization, id), delivery.developmentToken(CredentialSecret.encode(secret)));
    }

    @Transactional(readOnly = true)
    public PageResponse<Invitation> list(UUID organization, int page, int size) {
        authorization.requireOrganizationPermission(organization, MEMBER_INVITE);
        var paging = paging(page, size);
        long count = jdbc.sql("select count(*) from organization_invitations where organization_id=:organization")
                .param("organization", organization).query(Long.class).single();
        var rows = jdbc.sql("""
                select id,email,role,status,expires_at from organization_invitations where organization_id=:organization
                order by created_at desc,id desc limit :size offset :offset
                """).param("organization", organization).param("size", size).param("offset", paging.getOffset())
                .query(InvitationService::map).list();
        return PageResponse.from(new PageImpl<>(rows, paging, count));
    }

    @Transactional
    public void revoke(UUID organization, UUID id) {
        var actor = organizations.lockFor(organization, MEMBER_INVITE);
        var invitation = get(organization, id);
        OrganizationService.requireManageable(actor.role(), invitation.role());
        if (invitation.status() == InvitationStatus.ACCEPTED) {
            throw denied(HttpStatus.CONFLICT, "INVITATION_ALREADY_USED");
        }
        if (invitation.status() == InvitationStatus.PENDING) {
            jdbc.sql("update organization_invitations set status='REVOKED' where organization_id=:organization and id=:id")
                    .param("organization", organization).param("id", id).update();
            audit.record(actor, "INVITATION_REVOKED", "INVITATION", id);
        }
    }

    public void accept() {
        users.requireCurrentUser();
        throw denied(HttpStatus.FORBIDDEN, "VERIFIED_EMAIL_REQUIRED");
    }

    private Invitation get(UUID organization, UUID id) {
        return jdbc.sql("""
                select id,email,role,status,expires_at from organization_invitations where organization_id=:organization and id=:id
                """).param("organization", organization).param("id", id).query(InvitationService::map).optional()
                .orElseThrow(() -> denied(HttpStatus.NOT_FOUND, "INVITATION_NOT_FOUND"));
    }

    private static Invitation map(ResultSet row, int index) throws SQLException {
        return new Invitation(row.getObject("id", UUID.class), row.getString("email"),
                OrganizationRole.valueOf(row.getString("role")), InvitationStatus.valueOf(row.getString("status")),
                row.getObject("expires_at", OffsetDateTime.class).toInstant());
    }

    public record Invitation(UUID id, String email, OrganizationRole role, InvitationStatus status, Instant expiresAt) {}
    public record Issued(Invitation invitation, String developmentToken) {}
}
