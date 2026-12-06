package com.datasync.document.controller;

import com.datasync.common.response.PageResponse;
import com.datasync.document.dto.DocumentResponse;
import com.datasync.document.service.DocumentQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/collections/{collectionId}/documents")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "400", description = "Invalid request parameters")
@ApiResponse(responseCode = "401", description = "Missing or invalid platform identity")
@ApiResponse(responseCode = "404", description = "Resource absent or inaccessible")
@ApiResponse(responseCode = "500", description = "Unexpected server error")
public class DocumentController {
    private final DocumentQueryService documents;

    @GetMapping
    @Operation(summary = "List active documents in a collection",
            description = "Excludes tombstones. Page starts at 0. Size is 1 to 50.")
    @ApiResponse(responseCode = "200", description = "Page of active documents")
    public PageResponse<DocumentResponse> list(@PathVariable UUID projectId, @PathVariable UUID collectionId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return documents.getDocuments(projectId, collectionId, page, size);
    }

    @GetMapping("/{documentId}")
    @Operation(summary = "Read an active document in a collection",
            description = "Returns generic JSON data and the current optimistic version.")
    @ApiResponse(responseCode = "200", description = "Active document")
    public DocumentResponse get(@PathVariable UUID projectId, @PathVariable UUID collectionId,
            @PathVariable UUID documentId) {
        return documents.getDocument(projectId, collectionId, documentId);
    }
}
