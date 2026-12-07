package com.datasync.audit;

import com.datasync.security.authorization.AuthorizationService;
import com.datasync.common.response.PageResponse;
import com.datasync.security.tenant.TenantContext;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static com.datasync.security.authorization.AuthorizationService.denied;
import static com.datasync.security.authorization.Permission.AUDIT_READ;

@Service
@RequiredArgsConstructor
public class SecurityAuditService {
    private final JdbcClient jdbc;
    private final AuthorizationService authorization;

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(TenantContext actor, String action, String resourceType, UUID resourceId) {
        jdbc.sql("""
                insert into security_audit_events(organization_id, project_id, actor_type, actor_id,
                    action, resource_type, resource_id)
                values (:organization, :project, :type, :actor, :action, :resourceType, :resource)
                """).param("organization", actor.organizationId()).param("project", actor.projectId())
                .param("type", actor.principalType().name()).param("actor", actor.principalId())
                .param("action", action).param("resourceType", resourceType).param("resource", resourceId).update();
    }

    @Transactional(readOnly = true)
    public PageResponse<Event> list(UUID organization, String action, UUID project, Instant from, Instant to,
            int page, int size) {
        authorization.requireOrganizationPermission(organization, AUDIT_READ);
        var paging = paging(page, size);
        String filter = """
                from security_audit_events where organization_id = :organization
                  and (cast(:action as varchar) is null or action = :action)
                  and (cast(:project as uuid) is null or project_id = :project)
                  and (cast(:from as timestamptz) is null or created_at >= :from)
                  and (cast(:to as timestamptz) is null or created_at < :to)
                """;
        java.util.Map<String, Object> parameters = new java.util.HashMap<>();
        parameters.put("organization", organization);
        parameters.put("action", action);
        parameters.put("project", project);
        parameters.put("from", from == null ? null : from.atOffset(java.time.ZoneOffset.UTC));
        parameters.put("to", to == null ? null : to.atOffset(java.time.ZoneOffset.UTC));
        long count = jdbc.sql("select count(*) " + filter).params(parameters).query(Long.class).single();
        var rows = jdbc.sql("select * " + filter + " order by created_at desc, id desc limit :size offset :offset")
                .params(parameters).param("size", size).param("offset", paging.getOffset())
                .query((row, index) -> new Event(row.getObject("id", UUID.class),
                        row.getObject("project_id", UUID.class), row.getString("actor_type"),
                        row.getObject("actor_id", UUID.class), row.getString("action"), row.getString("resource_type"),
                        row.getObject("resource_id", UUID.class), row.getString("outcome"),
                        row.getObject("created_at", OffsetDateTime.class).toInstant())).list();
        return PageResponse.from(new PageImpl<>(rows, paging, count));
    }

    public static PageRequest paging(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw denied(HttpStatus.BAD_REQUEST, "INVALID_PAGINATION");
        }
        return PageRequest.of(page, size);
    }

    public record Event(UUID id, UUID projectId, String actorType, UUID actorId, String action,
            String resourceType, UUID resourceId, String outcome, Instant createdAt) {}
}
