package com.datasync.sync.controller;

import com.datasync.sync.dto.PullRequest;
import com.datasync.sync.dto.PullResponse;
import com.datasync.sync.service.PullSynchronizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionTimedOutException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@SecurityRequirement(name = "apiKeyAuth")
@SecurityRequirement(name = "deviceAuth")
public class PullController {
    private static final String EMPTY = """
            {"projectId":"10000000-0000-4000-8000-000000000001","cursor":12,
             "nextCursor":12,"hasMore":false,"count":0,"changes":[]}
            """;
    private static final String PAGE = """
            {"projectId":"10000000-0000-4000-8000-000000000001","cursor":10,
             "nextCursor":11,"hasMore":true,"count":1,"changes":[
               {"cursor":11,"collectionId":"20000000-0000-4000-8000-000000000001",
                "documentId":"30000000-0000-4000-8000-000000000001","operationType":"DELETE",
                "version":2,"snapshot":null,"createdAt":"2026-12-06T10:00:00Z"}]}
            """;
    private final PullSynchronizationService synchronization;

    @Operation(summary = "Read committed changes after a project cursor",
            description = "Start at zero. Apply changes in order, including tombstones, then persist nextCursor. "
                    + "If hasMore is true, fetch another page. Commit the cursor with the changes on the client.")
    @ApiResponse(responseCode = "200", description = "Ordered page, including empty pages",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = PullResponse.class),
                    examples = {@ExampleObject(name = "Tombstone page", value = PAGE),
                            @ExampleObject(name = "Empty page", value = EMPTY)}))
    @ApiResponse(responseCode = "400", description = "Invalid query parameter or cursor ahead of the server")
    @ApiResponse(responseCode = "401", description = "Missing or invalid identity")
    @ApiResponse(responseCode = "404", description = "Project or device absent or inaccessible")
    @ApiResponse(responseCode = "503", description = "Synchronization storage temporarily unavailable")
    @GetMapping("/api/v1/projects/{projectId}/sync/pull")
    public ResponseEntity<PullResponse> pull(@PathVariable UUID projectId,
            @Parameter(required = true, schema = @Schema(type = "string", format = "uuid"))
            @RequestParam(required = false) String deviceId,
            @Parameter(schema = @Schema(type = "integer", format = "int64", defaultValue = "0", minimum = "0"))
            @RequestParam(required = false) String cursor,
            @Parameter(schema = @Schema(type = "integer", defaultValue = "100", minimum = "1", maximum = "500"))
            @RequestParam(required = false) String limit) {
        PullRequest request = new PullRequest(parseDevice(deviceId), parseCursor(cursor), parseLimit(limit));
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(synchronization.pull(projectId, request));
        } catch (DataAccessResourceFailureException | CannotCreateTransactionException
                | QueryTimeoutException | TransactionTimedOutException e) {
            throw error(HttpStatus.SERVICE_UNAVAILABLE, "SYNC_TEMPORARILY_UNAVAILABLE", "Pull storage is temporarily unavailable");
        }
    }

    private static UUID parseDevice(String value) {
        if (value != null && value.length() == 36) {
            try {
                return UUID.fromString(value);
            } catch (IllegalArgumentException ignored) {
                // Use the same response for missing and malformed identifiers.
            }
        }
        throw error(HttpStatus.BAD_REQUEST, "INVALID_DEVICE_ID", "A valid deviceId is required");
    }

    private static long parseCursor(String value) {
        try {
            long cursor = value == null ? 0 : Long.parseLong(value);
            if (cursor >= 0) {
                return cursor;
            }
        } catch (NumberFormatException ignored) {
            // Report the query field without echoing its value.
        }
        throw error(HttpStatus.BAD_REQUEST, "INVALID_CURSOR", "Cursor must be a nonnegative 64-bit integer");
    }

    private static int parseLimit(String value) {
        try {
            int limit = value == null ? PullRequest.DEFAULT_LIMIT : Integer.parseInt(value);
            if (limit >= 1 && limit <= PullRequest.MAX_LIMIT) {
                return limit;
            }
        } catch (NumberFormatException ignored) {
            // Report the query field without echoing its value.
        }
        throw error(HttpStatus.BAD_REQUEST, "INVALID_PULL_LIMIT", "Limit must be between 1 and 500");
    }

    private static ResponseStatusException error(HttpStatus status, String code, String detail) {
        var error = new ResponseStatusException(status, detail);
        error.getBody().setProperty("errorCode", code);
        return error;
    }
}
