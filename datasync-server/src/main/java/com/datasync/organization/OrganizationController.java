package com.datasync.organization;

import com.datasync.audit.SecurityAuditService;
import com.datasync.common.response.PageResponse;
import com.datasync.project.dto.ProjectResponse;
import com.datasync.project.dto.CreateProjectRequest;
import com.datasync.project.service.ProjectService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import static com.datasync.security.authorization.AuthorizationService.denied;

@RestController
@RequestMapping("/api/v1/organizations")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class OrganizationController {
    private final OrganizationService organizations;
    private final InvitationService invitations;
    private final ProjectService projects;
    private final SecurityAuditService audit;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrganizationService.Organization create(@Valid @RequestBody Create body) {
        return organizations.create(body.name(), body.slug(), body.description());
    }

    @GetMapping
    public PageResponse<OrganizationService.Organization> list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return organizations.list(page, size);
    }

    @GetMapping("/{organizationId}")
    public OrganizationService.Organization get(@PathVariable UUID organizationId) {
        return organizations.get(organizationId);
    }

    @PatchMapping("/{organizationId}")
    public OrganizationService.Organization update(@PathVariable UUID organizationId, @RequestBody JsonNode body) {
        var name = body.path("name");
        var description = body.path("description");
        if (!body.isObject() || body.size() == 0 || body.size() != (body.has("name") ? 1 : 0) + (body.has("description") ? 1 : 0)
                || (body.has("name") && (!name.isTextual() || name.asText().isBlank() || name.asText().length() > 100))
                || (body.hasNonNull("description") && (!description.isTextual() || description.asText().length() > 500))) {
            throw denied(HttpStatus.BAD_REQUEST, "INVALID_ORGANIZATION_UPDATE");
        }
        return organizations.update(organizationId, name.textValue(), description.textValue(), body.has("description"));
    }

    @GetMapping("/{organizationId}/members")
    public PageResponse<OrganizationService.Member> members(@PathVariable UUID organizationId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return organizations.members(organizationId, page, size);
    }

    @PatchMapping("/{organizationId}/members/{memberId}")
    public OrganizationService.Member changeRole(@PathVariable UUID organizationId, @PathVariable UUID memberId,
            @Valid @RequestBody ChangeRole body) {
        return organizations.changeRole(organizationId, memberId, body.role());
    }

    @DeleteMapping("/{organizationId}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable UUID organizationId, @PathVariable UUID memberId) {
        organizations.remove(organizationId, memberId);
    }

    @PostMapping("/{organizationId}/transfer-ownership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void transfer(@PathVariable UUID organizationId, @Valid @RequestBody Transfer body) {
        organizations.transfer(organizationId, body.newOwnerUserId());
    }

    @PostMapping("/{organizationId}/invitations")
    public ResponseEntity<InvitationService.Issued> invite(@PathVariable UUID organizationId, @Valid @RequestBody Invite body) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(invitations.invite(organizationId, body.email(), body.role()));
    }

    @GetMapping("/{organizationId}/invitations")
    public PageResponse<InvitationService.Invitation> invitations(@PathVariable UUID organizationId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return invitations.list(organizationId, page, size);
    }

    @PostMapping("/{organizationId}/invitations/{invitationId}/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable UUID organizationId, @PathVariable UUID invitationId) {
        invitations.revoke(organizationId, invitationId);
    }

    @PostMapping("/invitations/accept")
    public void accept(@Valid @RequestBody Accept body) {
        invitations.accept();
    }

    @PostMapping("/{organizationId}/projects")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectResponse createProject(@PathVariable UUID organizationId, @Valid @RequestBody CreateProjectRequest request) {
        return projects.createProject(organizationId, request);
    }

    @GetMapping("/{organizationId}/projects")
    public PageResponse<ProjectResponse> listProjects(@PathVariable UUID organizationId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return projects.getOrganizationProjects(organizationId, page, size);
    }

    @GetMapping("/{organizationId}/audit-events")
    public PageResponse<SecurityAuditService.Event> audit(@PathVariable UUID organizationId, @RequestParam(required = false) String action,
            @RequestParam(required = false) UUID projectId, @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return audit.list(organizationId, action, projectId, from, to, page, size);
    }

    public record Create(@NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 100) @Pattern(regexp = "(?!personal-)[a-z0-9]+(?:-[a-z0-9]+)*") String slug,
            @Size(max = 500) String description) {}
    public record ChangeRole(@NotNull OrganizationRole role) {}
    public record Transfer(@NotNull UUID newOwnerUserId) {}
    public record Invite(@NotBlank @Email @Size(max = 254) String email, @NotNull OrganizationRole role) {}
    public record Accept(@NotBlank @Size(max = 128) String token) {}
}
