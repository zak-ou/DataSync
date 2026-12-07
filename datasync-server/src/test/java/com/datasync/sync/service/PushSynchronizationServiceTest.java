package com.datasync.sync.service;

import com.datasync.document.validation.DocumentDataValidator;
import com.datasync.observability.metrics.PushMetrics;
import com.datasync.document.validation.DocumentLimits;
import com.datasync.sync.config.SyncProperties;
import com.datasync.sync.dto.PushOperationRequest;
import com.datasync.sync.dto.PushOperationResult;
import com.datasync.sync.dto.PushRequest;
import com.datasync.sync.enums.PushResultStatus;
import com.datasync.sync.enums.SyncErrorCode;
import com.datasync.sync.validation.PushOperationValidator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PushSynchronizationServiceTest {
    private final ObjectMapper json = new ObjectMapper();
    private final SyncOperationRecordingService recording = mock(SyncOperationRecordingService.class);
    private final SyncOperationProcessor processor = mock(SyncOperationProcessor.class);
    private final PushOperationValidator validator = new PushOperationValidator(
            new DocumentDataValidator(json, new DocumentLimits(256, 8)));
    private final PushSynchronizationService service = new PushSynchronizationService(
            new SyncProperties(4, 1024), validator, recording, processor,
            new PushMetrics(new SimpleMeterRegistry()));
    private final UUID project = UUID.randomUUID();
    private final UUID device = UUID.randomUUID();

    @Test
    void rejectsEmptyAndOversizeBatchesBeforeAuthorizing() {
        var node = json.createObjectNode();
        for (var entries : List.of(List.<com.fasterxml.jackson.databind.JsonNode>of(),
                List.<com.fasterxml.jackson.databind.JsonNode>of(node, node, node, node, node))) {
            assertThatThrownBy(() -> service.push(project, new PushRequest(device, entries)))
                    .isInstanceOf(ResponseStatusException.class);
        }
        verifyNoInteractions(recording, processor);
    }

    @Test
    void keepsOrderAndAggregatesAppliedRejectedAndFailedResults() {
        UUID document = UUID.randomUUID();
        ObjectNode first = operation(document);
        ObjectNode repeated = operation(document);
        ObjectNode invalid = operation(UUID.randomUUID()).put("type", "RESTORE");
        ObjectNode last = operation(UUID.randomUUID());
        doThrow(new IllegalStateException("metadata unavailable")).when(recording).markExchange(eq(project), eq(device), any());
        when(processor.process(eq(project), eq(device), any(PushOperationRequest.class), any(BooleanSupplier.class))).thenAnswer(call -> {
            PushOperationRequest op = call.getArgument(2);
            BooleanSupplier firstMutation = call.getArgument(3);
            if (!firstMutation.getAsBoolean()) {
                return PushOperationResult.rejected(op.operationId(), SyncErrorCode.REPEATED_DOCUMENT);
            }
            return op.documentId().equals(document) ? PushOperationResult.applied(op.operationId(), 0)
                    : PushOperationResult.failed(op.operationId());
        });
        var result = service.push(project, new PushRequest(device, List.of(first, repeated, invalid, last)));
        assertThat(result.totalOperations()).isEqualTo(4);
        assertThat(result.appliedOperations()).isOne();
        assertThat(result.rejectedOperations()).isEqualTo(2);
        assertThat(result.failedOperations()).isOne();
        assertThat(result.conflictOperations()).isZero();
        assertThat(result.results()).extracting(PushOperationResult::status).containsExactly(
                PushResultStatus.APPLIED, PushResultStatus.REJECTED, PushResultStatus.REJECTED, PushResultStatus.FAILED);
        assertThat(result.results()).extracting(row -> row.operationId().toString()).containsExactly(
                first.path("operationId").asText(), repeated.path("operationId").asText(),
                invalid.path("operationId").asText(), last.path("operationId").asText());
    }

    private ObjectNode operation(UUID document) {
        var node = json.createObjectNode().put("operationId", UUID.randomUUID().toString())
                .put("collectionId", UUID.randomUUID().toString()).put("documentId", document.toString())
                .put("type", "CREATE");
        node.putObject("data").put("qty", 1);
        return node;
    }
}
