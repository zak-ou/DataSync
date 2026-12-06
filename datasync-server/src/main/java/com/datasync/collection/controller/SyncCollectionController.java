package com.datasync.collection.controller;

import com.datasync.collection.dto.CollectionResponse;
import com.datasync.collection.dto.CreateCollectionRequest;
import com.datasync.collection.service.SyncCollectionService;
import com.datasync.common.response.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/collections")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "400", description = "Invalid request")
@ApiResponse(responseCode = "401", description = "Missing or invalid platform identity")
@ApiResponse(responseCode = "404", description = "Project or collection absent or inaccessible")
@ApiResponse(responseCode = "500", description = "Unexpected server error")
public class SyncCollectionController {
    private final SyncCollectionService collections;

    @PostMapping
    @Operation(summary = "Create a collection in an owned project",
            description = "Use a technical name matching ^[a-z][a-z0-9_]{0,99}$. The name is unique within the project.")
    @ApiResponse(responseCode = "201", description = "Collection created, with its URI in Location")
    @ApiResponse(responseCode = "409", description = "Name already used in this project")
    public ResponseEntity<CollectionResponse> create(@PathVariable UUID projectId,
            @Valid @RequestBody CreateCollectionRequest request) {
        var collection = collections.createCollection(projectId, request);
        var location = URI.create("/api/v1/projects/" + projectId + "/collections/" + collection.id());
        return ResponseEntity.created(location).body(collection);
    }

    @GetMapping
    @Operation(summary = "List collections in an owned project", description = "Page starts at 0. Size is 1 to 100.")
    @ApiResponse(responseCode = "200", description = "Page of collections")
    public PageResponse<CollectionResponse> list(@PathVariable UUID projectId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return collections.getCollections(projectId, page, size);
    }

    @GetMapping("/{collectionId}")
    @Operation(summary = "Read a collection within its project")
    @ApiResponse(responseCode = "200", description = "Collection details")
    public CollectionResponse get(@PathVariable UUID projectId, @PathVariable UUID collectionId) {
        return collections.getCollection(projectId, collectionId);
    }
}
