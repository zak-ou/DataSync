package com.datasync.security.credential;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/projects/{projectId}")
@RequiredArgsConstructor
public class CredentialController {
    private final CredentialManagementService credentials;

    @PostMapping("/api-keys")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<CredentialManagementService.Issued> create(@PathVariable UUID projectId,
            @Valid @RequestBody CreateKey body) {
        return issued(credentials.createKey(projectId, body.name(), body.scopes(), body.expiresInDays()));
    }

    @GetMapping("/api-keys")
    @SecurityRequirement(name = "bearerAuth")
    public List<CredentialManagementService.Key> keys(@PathVariable UUID projectId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return credentials.keys(projectId, page, size);
    }

    @PostMapping("/api-keys/{keyId}/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = "bearerAuth")
    public void revokeKey(@PathVariable UUID projectId, @PathVariable UUID keyId) {
        credentials.revokeKey(projectId, keyId);
    }

    @PostMapping("/devices/{deviceId}/credentials")
    @SecurityRequirement(name = "bearerAuth")
    @SecurityRequirement(name = "apiKeyAuth")
    public ResponseEntity<CredentialManagementService.Issued> provision(@PathVariable UUID projectId,
            @PathVariable UUID deviceId, @Valid @RequestBody Provision body) {
        return issued(credentials.provision(projectId, deviceId, body.expiresInDays(), body.sharedProjectData()));
    }

    @GetMapping("/devices/{deviceId}/credentials")
    @SecurityRequirement(name = "bearerAuth")
    public List<CredentialManagementService.DeviceCredential> credentials(@PathVariable UUID projectId, @PathVariable UUID deviceId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return credentials.deviceCredentials(projectId, deviceId, page, size);
    }

    @PostMapping("/devices/{deviceId}/credentials/{credentialId}/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = "bearerAuth")
    public void revokeDevice(@PathVariable UUID projectId, @PathVariable UUID deviceId, @PathVariable UUID credentialId) {
        credentials.revokeDevice(projectId, deviceId, credentialId);
    }

    private ResponseEntity<CredentialManagementService.Issued> issued(CredentialManagementService.Issued credential) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(credential);
    }

    public record CreateKey(@NotBlank @Size(max = 100) String name,
            @NotEmpty @Size(max = 3) Set<@NotBlank @Size(max = 32) String> scopes, @Min(1) int expiresInDays) {}
    public record Provision(@Min(1) int expiresInDays, boolean sharedProjectData) {}
}
