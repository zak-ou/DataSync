package com.datasync.organization;

import com.datasync.audit.SecurityAuditService;
import com.datasync.common.response.PageResponse;
import com.datasync.security.authorization.AuthorizationService;
import com.datasync.security.authorization.Permission;
import com.datasync.security.authorization.RolePermissionMapping;
import com.datasync.security.service.CurrentUserService;
import com.datasync.security.tenant.TenantContext;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.datasync.audit.SecurityAuditService.paging;
import static com.datasync.organization.OrganizationRole.*;
import static com.datasync.security.authorization.AuthorizationService.denied;
import static com.datasync.security.authorization.Permission.*;
import static com.datasync.security.tenant.TenantContext.PrincipalType.PLATFORM_USER;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrganizationService {
    private final JdbcClient jdbc;
    private final CurrentUserService users;
    private final AuthorizationService authorization;
    private final SecurityAuditService audit;
    private final Clock clock;

    @Transactional
    public Organization create(String name, String slug, String description) {
        UUID user = users.requireCurrentUser().getId();
        UUID organization = UUID.randomUUID();
        int inserted = jdbc.sql("""
                insert into organizations(id, name, slug, description, created_by)
                values (:id, :name, :slug, :description, :user) on conflict (slug) do nothing
                """).param("id", organization).param("name", name.strip()).param("slug", slug)
                .param("description", description).param("user", user).update();
        if (inserted == 0) {
            throw denied(HttpStatus.CONFLICT, "ORGANIZATION_SLUG_EXISTS");
        }
        jdbc.sql("""
                insert into organization_members(organization_id, user_id, role) values (:id, :user, 'OWNER')
                """).param("id", organization).param("user", user).update();
        var actor = new TenantContext(organization, null, null, user, PLATFORM_USER, OWNER,
                RolePermissionMapping.permissions(OWNER));
        audit.record(actor, "ORGANIZATION_CREATED", "ORGANIZATION", organization);
        return organization(organization, OWNER);
    }

    public PageResponse<Organization> list(int page, int size) {
        var paging = paging(page, size);
        UUID user = users.requireCurrentUser().getId();
        long count = jdbc.sql("select count(*) from organization_members where user_id=:user")
                .param("user", user).query(Long.class).single();
        var rows = jdbc.sql("""
                select o.*, m.role from organizations o join organization_members m on m.organization_id=o.id
                where m.user_id=:user order by o.created_at desc, o.id desc limit :size offset :offset
                """).param("user", user).param("size", size).param("offset", paging.getOffset())
                .query((row, index) -> mapOrganization(row, OrganizationRole.valueOf(row.getString("role")))).list();
        return PageResponse.from(new PageImpl<>(rows, paging, count));
    }

    public Organization get(UUID id) {
        return organization(id, authorization.requireOrganizationPermission(id, ORGANIZATION_READ).role());
    }

    @Transactional
    public Organization update(UUID id, String name, String description, boolean descriptionPresent) {
        var actor = lockFor(id, ORGANIZATION_UPDATE);
        jdbc.sql("""
                update organizations set name=coalesce(:name,name),
                    description=case when :present then :description else description end, updated_at=now() where id=:id
                """).param("id", id).param("name", name == null ? null : name.strip())
                .param("description", description).param("present", descriptionPresent).update();
        return organization(id, actor.role());
    }

    public PageResponse<Member> members(UUID organization, int page, int size) {
        authorization.requireOrganizationPermission(organization, MEMBER_READ);
        var paging = paging(page, size);
        long count = jdbc.sql("select count(*) from organization_members where organization_id=:organization")
                .param("organization", organization).query(Long.class).single();
        var rows = jdbc.sql("""
                select * from organization_members where organization_id=:organization
                order by created_at desc, id desc limit :size offset :offset
                """).param("organization", organization).param("size", size).param("offset", paging.getOffset())
                .query(OrganizationService::mapMember).list();
        return PageResponse.from(new PageImpl<>(rows, paging, count));
    }

    @Transactional
    public Member changeRole(UUID organization, UUID memberId, OrganizationRole role) {
        var actor = lockFor(organization, MEMBER_UPDATE);
        var member = member(organization, memberId);
        requireManageable(actor.role(), member.role());
        requireManageable(actor.role(), role);
        updateRole(organization, memberId, role);
        audit.record(actor, "MEMBER_ROLE_CHANGED", "MEMBER", memberId);
        return member(organization, memberId);
    }

    @Transactional
    public void remove(UUID organization, UUID memberId) {
        var actor = lockFor(organization, MEMBER_REMOVE);
        requireManageable(actor.role(), member(organization, memberId).role());
        jdbc.sql("delete from organization_members where organization_id=:organization and id=:id")
                .param("organization", organization).param("id", memberId).update();
        audit.record(actor, "MEMBER_REMOVED", "MEMBER", memberId);
    }

    @Transactional
    public void transfer(UUID organization, UUID newOwner) {
        var actor = lockFor(organization, ORGANIZATION_TRANSFER_OWNERSHIP);
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken authentication)
                || authentication.getToken().getIssuedAt() == null
                || authentication.getToken().getIssuedAt().isBefore(clock.instant().minusSeconds(300))
                || authentication.getToken().getIssuedAt().isAfter(clock.instant())) {
            throw denied(HttpStatus.FORBIDDEN, "RECENT_AUTHENTICATION_REQUIRED");
        }
        if (actor.principalId().equals(newOwner)) {
            throw denied(HttpStatus.BAD_REQUEST, "INVALID_ROLE_TRANSITION");
        }
        var target = jdbc.sql("select * from organization_members where organization_id=:organization and user_id=:user")
                .param("organization", organization).param("user", newOwner).query(OrganizationService::mapMember)
                .optional().orElseThrow(() -> denied(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND"));
        jdbc.sql("""
                update organization_members set role='ADMIN', updated_at=now()
                where organization_id=:organization and user_id=:actor and role='OWNER'
                """).param("organization", organization).param("actor", actor.principalId()).update();
        updateRole(organization, target.id(), OWNER);
        audit.record(actor, "OWNERSHIP_TRANSFERRED", "MEMBER", target.id());
    }

    TenantContext lockFor(UUID organization, Permission permission) {
        authorization.requireOrganizationPermission(organization, permission);
        jdbc.sql("select id from organizations where id=:id for update").param("id", organization).query(UUID.class).single();
        return authorization.requireOrganizationPermission(organization, permission);
    }

    static void requireManageable(OrganizationRole actor, OrganizationRole target) {
        if (target == OWNER || (target == ADMIN && actor != OWNER)) {
            throw denied(HttpStatus.FORBIDDEN, "INVALID_ROLE_TRANSITION");
        }
    }

    private void updateRole(UUID organization, UUID member, OrganizationRole role) {
        jdbc.sql("update organization_members set role=:role, updated_at=now() where organization_id=:organization and id=:id")
                .param("organization", organization).param("id", member).param("role", role.name()).update();
    }

    private Member member(UUID organization, UUID id) {
        return jdbc.sql("select * from organization_members where organization_id=:organization and id=:id")
                .param("organization", organization).param("id", id).query(OrganizationService::mapMember).optional()
                .orElseThrow(() -> denied(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND"));
    }

    private Organization organization(UUID id, OrganizationRole role) {
        return jdbc.sql("select * from organizations where id=:id").param("id", id)
                .query((row, index) -> mapOrganization(row, role)).single();
    }

    private static Organization mapOrganization(ResultSet row, OrganizationRole role) throws SQLException {
        return new Organization(row.getObject("id", UUID.class), row.getString("name"), row.getString("slug"),
                row.getString("description"), OrganizationStatus.valueOf(row.getString("status")), role,
                row.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static Member mapMember(ResultSet row, int index) throws SQLException {
        return new Member(row.getObject("id", UUID.class), row.getObject("user_id", UUID.class),
                OrganizationRole.valueOf(row.getString("role")), row.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    public record Organization(UUID id, String name, String slug, String description, OrganizationStatus status,
            OrganizationRole myRole, Instant createdAt) {}
    public record Member(UUID id, UUID userId, OrganizationRole role, Instant createdAt) {}
}
