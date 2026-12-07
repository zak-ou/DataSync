package com.datasync.sync.controller;

import com.datasync.sync.dto.PushRequest;
import com.datasync.sync.dto.PushResponse;
import com.datasync.sync.service.PushSynchronizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@SecurityRequirement(name = "apiKeyAuth")
@SecurityRequirement(name = "deviceAuth")
public class PushController {
    private static final String REQUEST_EXAMPLE = """
            {"deviceId":"10000000-0000-4000-8000-000000000001","operations":[
              {"operationId":"20000000-0000-4000-8000-000000000001",
               "collectionId":"30000000-0000-4000-8000-000000000001",
               "documentId":"40000000-0000-4000-8000-000000000001","type":"CREATE","data":{"stock":8}},
              {"operationId":"20000000-0000-4000-8000-000000000002",
               "collectionId":"30000000-0000-4000-8000-000000000001",
               "documentId":"40000000-0000-4000-8000-000000000002","type":"UPDATE","baseVersion":3,"data":{"stock":7}},
              {"operationId":"20000000-0000-4000-8000-000000000003",
               "collectionId":"30000000-0000-4000-8000-000000000001",
               "documentId":"40000000-0000-4000-8000-000000000003","type":"DELETE","baseVersion":1}
            ]}
            """;
    private static final String RESPONSE_EXAMPLE = """
            {"totalOperations":3,"appliedOperations":1,"conflictOperations":1,"rejectedOperations":1,"failedOperations":0,
             "replayedOperations":1,
             "results":[
               {"operationId":"20000000-0000-4000-8000-000000000001","status":"APPLIED","resultVersion":0,"retryable":false,"replayed":true},
               {"operationId":"20000000-0000-4000-8000-000000000002","status":"CONFLICT","currentVersion":4,
                "errorCode":"VERSION_MISMATCH","retryable":false,"replayed":false},
               {"operationId":"20000000-0000-4000-8000-000000000003","status":"REJECTED",
                "errorCode":"IDEMPOTENCY_KEY_REUSED","retryable":false,"replayed":false}]}
            """;
    private static final String FIRST_EXAMPLE = """
            {"totalOperations":1,"appliedOperations":1,"conflictOperations":0,"rejectedOperations":0,
             "failedOperations":0,"replayedOperations":0,"results":[
               {"operationId":"20000000-0000-4000-8000-000000000001","status":"APPLIED","resultVersion":0,
                "retryable":false,"replayed":false}]}
            """;

    private final PushRequestReader requests;
    private final PushSynchronizationService synchronization;

    @Operation(summary = "Push an ordered batch of document mutations",
            description = "operationId is a client-generated UUID for one mutation. Each operation commits independently. "
                    + "After a lost response or a retryable failure, resend the same operationId and content in the same scope. "
                    + "A durable result returns its original status and versions with replayed=true. Use a new UUID for any "
                    + "corrected operation. Changed content yields IDEMPOTENCY_KEY_REUSED. Legacy IDs remain reserved and "
                    + "may yield LEGACY_OPERATION_RESULT_UNAVAILABLE. Results are retained while their audit rows exist. "
                    + "OPERATION_IN_PROGRESS and INTERNAL_ERROR allow retrying the original operation. "
                    + "An effective mutation commits with its journal entry. DELETE publishes a tombstone. "
                    + "Replays and unchanged updates produce no journal entry. A failed journal write rolls back the mutation. "
                    + "Defaults: 50 operations and a 2 MiB request.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = PushRequest.class),
                            examples = @ExampleObject(name = "Mixed batch", value = REQUEST_EXAMPLE))))
    @ApiResponse(responseCode = "200", description = "One ordered result per operation",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = PushResponse.class),
                    examples = {@ExampleObject(name = "First execution", value = FIRST_EXAMPLE),
                            @ExampleObject(name = "Replay, conflict and key reuse", value = RESPONSE_EXAMPLE)}))
    @ApiResponse(responseCode = "400", description = "Malformed JSON or invalid batch envelope")
    @ApiResponse(responseCode = "401", description = "Missing or invalid platform identity")
    @ApiResponse(responseCode = "403", description = "Request denied")
    @ApiResponse(responseCode = "404", description = "Project or device absent or inaccessible")
    @ApiResponse(responseCode = "413", description = "Body exceeds the configured byte limit")
    @ApiResponse(responseCode = "500", description = "Unexpected batch failure")
    @ApiResponse(responseCode = "503", description = "Storage temporarily unavailable")
    @PostMapping(path = "/api/v1/projects/{projectId}/sync/push", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public PushResponse push(@PathVariable UUID projectId, HttpServletRequest request) {
        var parsed = requests.readWithSize(request);
        return synchronization.push(projectId, parsed.request(), parsed.bytes());
    }
}
