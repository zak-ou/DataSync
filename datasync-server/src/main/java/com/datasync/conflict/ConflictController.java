package com.datasync.conflict;

import com.datasync.collection.dto.CollectionResponse;
import com.datasync.common.response.PageResponse;
import com.datasync.sync.validation.PushOperationValidator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.core.JsonParser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import static com.datasync.conflict.ConflictManagementService.error;

@RestController
@RequestMapping("/api/v1/projects/{projectId}")
@SecurityRequirement(name = "bearerAuth")
public class ConflictController {
    private final ConflictManagementService conflicts;
    private final ObjectReader requestReader;

    public ConflictController(ConflictManagementService conflicts, ObjectMapper mapper) {
        this.conflicts = conflicts;
        requestReader = mapper.copy().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).readerFor(JsonNode.class)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }

    @Operation(summary = "Configure conflict strategy for a collection")
    @PatchMapping("/collections/{collectionId}/conflict-strategy")
    public CollectionResponse configure(@PathVariable UUID projectId, @PathVariable UUID collectionId,
            HttpServletRequest request) {
        JsonNode body = readBody(request, false);
        if (!body.isObject() || body.size() != 1) {
            throw invalidRequest();
        }
        return conflicts.configure(projectId, collectionId, readEnum(body.get("strategy"), ResolutionStrategy.class));
    }

    @Operation(summary = "List project conflicts without snapshots")
    @GetMapping("/conflicts")
    public PageResponse<ConflictSummary> list(@PathVariable UUID projectId,
            @RequestParam(required = false) ConflictStatus status,
            @RequestParam(required = false) UUID collectionId,
            @RequestParam(required = false) UUID documentId,
            @RequestParam(required = false) ConflictType conflictType,
            @RequestParam(required = false) ResolutionStrategy strategy,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return conflicts.list(projectId, status, collectionId, documentId, conflictType, strategy, page, size);
    }

    @Operation(summary = "Read historical conflict snapshots")
    @GetMapping("/conflicts/{conflictId}")
    public ResponseEntity<ConflictResponse> get(@PathVariable UUID projectId, @PathVariable UUID conflictId) {
        return privateResponse(conflicts.get(projectId, conflictId));
    }

    @Operation(summary = "Resolve a pending conflict idempotently against the expected server version",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                content = @io.swagger.v3.oas.annotations.media.Content(
                    schema = @io.swagger.v3.oas.annotations.media.Schema(implementation = ResolveConflictRequest.class))))
    @PostMapping("/conflicts/{conflictId}/resolve")
    public ResponseEntity<ConflictResponse> resolve(@PathVariable UUID projectId, @PathVariable UUID conflictId,
            HttpServletRequest request) {
        JsonNode body = readBody(request, false);
        validateFields(body, Set.of("resolutionId", "decision", "expectedServerVersion", "resolvedData"));
        UUID id = PushOperationValidator.readUuid(body.path("resolutionId"));
        var version = body.path("expectedServerVersion");
        var decision = readEnum(body.get("decision"), ManualResolutionDecision.class);
        if (id == null || !version.isIntegralNumber() || !version.canConvertToLong() || version.longValue() < 0
                || (decision == ManualResolutionDecision.USE_CUSTOM) != body.has("resolvedData")) {
            throw invalidRequest();
        }
        try {
            return privateResponse(conflicts.resolve(projectId, conflictId,
                    new ResolveConflictRequest(id, decision, version.longValue(), body.get("resolvedData"))));
        } catch (DataIntegrityViolationException failure) {
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                        && "uk_sync_conflicts_resolution_id".equals(violation.getConstraintName())) {
                    throw error(HttpStatus.CONFLICT, "RESOLUTION_ID_REUSED", "Resolution ID is already in use");
                }
            }
            throw failure;
        }
    }

    @Operation(summary = "Dismiss a pending conflict without changing the document")
    @PostMapping("/conflicts/{conflictId}/dismiss")
    public ResponseEntity<ConflictResponse> dismiss(@PathVariable UUID projectId, @PathVariable UUID conflictId,
            HttpServletRequest request) {
        JsonNode body = readBody(request, true);
        String reason = null;
        if (body != null) {
            validateFields(body, Set.of("reason"));
            var input = body.get("reason");
            if (input != null && !input.isNull()) {
                if (!input.isTextual() || input.textValue().isBlank() || input.textValue().length() > 240
                        || input.textValue().indexOf(0) >= 0) {
                    throw invalidRequest();
                }
                reason = input.textValue();
            }
        }
        return privateResponse(conflicts.dismiss(projectId, conflictId, reason));
    }

    private static void validateFields(JsonNode body, Set<String> accepted) {
        if (!body.isObject() || body.properties().stream().anyMatch(field -> !accepted.contains(field.getKey()))) {
            throw invalidRequest();
        }
    }

    private JsonNode readBody(HttpServletRequest request, boolean optional) {
        final int maxBytes = 2 * 1024 * 1024;
        try {
            byte[] content = request.getInputStream().readNBytes(maxBytes + 1);
            if (content.length > maxBytes) {
                throw error(HttpStatus.PAYLOAD_TOO_LARGE, "CONFLICT_BODY_TOO_LARGE", "Request body exceeds the limit");
            }
            if (optional && content.length == 0) {
                return null;
            }
            return requestReader.readValue(content);
        } catch (IOException e) {
            throw invalidRequest();
        }
    }

    private static <E extends Enum<E>> E readEnum(JsonNode input, Class<E> type) {
        if (input == null || !input.isTextual()) {
            throw invalidRequest();
        }
        try {
            return Enum.valueOf(type, input.textValue());
        } catch (IllegalArgumentException invalid) {
            throw invalidRequest();
        }
    }

    private static org.springframework.web.server.ResponseStatusException invalidRequest() {
        return error(HttpStatus.BAD_REQUEST, "INVALID_CONFLICT_REQUEST", "Request contains invalid fields");
    }

    private static ResponseEntity<ConflictResponse> privateResponse(ConflictResponse response) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }
}
