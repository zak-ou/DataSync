package com.datasync.sync.validation;

import com.datasync.document.validation.DocumentDataValidator;
import com.datasync.document.validation.DocumentLimits;
import com.datasync.sync.enums.OperationType;
import com.datasync.sync.enums.SyncErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class PushOperationValidatorTest {
    private final ObjectMapper json = new ObjectMapper();
    private final PushOperationValidator validator = new PushOperationValidator(
            new DocumentDataValidator(json, new DocumentLimits(64, 3)));

    @Test
    void acceptsCreateUpdateAndDeleteWithTheirOwnFieldRules() {
        var create = operation("CREATE");
        assertThat(validator.validate(create).type()).isEqualTo(OperationType.CREATE);
        var update = operation("UPDATE").put("baseVersion", 0);
        assertThat(validator.validate(update).baseVersion()).isZero();
        var delete = operation("DELETE").put("baseVersion", 1).putNull("data");
        assertThat(validator.validate(delete).data()).isNull();
    }

    @Test
    void rejectsMalformedIdentifiersUnknownTypesAndFields() {
        var absentId = operation("CREATE");
        absentId.remove("operationId");
        rejected(absentId, SyncErrorCode.INVALID_OPERATION);
        rejected(operation("CREATE").put("documentId", "1-1-1-1-1"), SyncErrorCode.INVALID_OPERATION);
        rejected(operation("RESTORE"), SyncErrorCode.INVALID_OPERATION);
        rejected(operation("CREATE").put("status", "APPLIED"), SyncErrorCode.INVALID_OPERATION);
    }

    @Test
    void rejectsForbiddenMissingNegativeOrNonIntegralVersions() {
        rejected(operation("CREATE").put("baseVersion", 0), SyncErrorCode.INVALID_BASE_VERSION);
        rejected(operation("UPDATE"), SyncErrorCode.INVALID_BASE_VERSION);
        rejected(operation("UPDATE").put("baseVersion", -1), SyncErrorCode.INVALID_BASE_VERSION);
        rejected(operation("UPDATE").put("baseVersion", 1.1), SyncErrorCode.INVALID_BASE_VERSION);
        rejected(operation("DELETE").put("baseVersion", "1"), SyncErrorCode.INVALID_BASE_VERSION);
    }

    @Test
    void rejectsNonObjectOversizeAndDeletePayloads() {
        rejected(operation("DELETE").put("baseVersion", 0), SyncErrorCode.INVALID_PAYLOAD);
        var array = operation("CREATE");
        array.putArray("data").add(1);
        rejected(array, SyncErrorCode.INVALID_PAYLOAD);
        var large = operation("UPDATE").put("baseVersion", 0);
        large.putObject("data").put("description", "x".repeat(80));
        rejected(large, SyncErrorCode.INVALID_PAYLOAD);
    }

    private ObjectNode operation(String type) {
        var operation = json.createObjectNode().put("operationId", UUID.randomUUID().toString())
                .put("collectionId", UUID.randomUUID().toString()).put("documentId", UUID.randomUUID().toString())
                .put("type", type);
        operation.putObject("data").put("qty", 1);
        return operation;
    }

    private void rejected(ObjectNode node, SyncErrorCode code) {
        assertThatThrownBy(() -> validator.validate(node))
                .isInstanceOfSatisfying(PushOperationValidator.InvalidOperation.class,
                        error -> assertThat(error.code()).isEqualTo(code));
    }
}
