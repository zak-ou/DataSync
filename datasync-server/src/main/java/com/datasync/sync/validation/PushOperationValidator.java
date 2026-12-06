package com.datasync.sync.validation;

import com.datasync.document.exception.InvalidDocumentException;
import com.datasync.document.validation.DocumentDataValidator;
import com.datasync.sync.dto.PushOperationRequest;
import com.datasync.sync.enums.OperationType;
import com.datasync.sync.enums.SyncErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PushOperationValidator {
    private static final Set<String> FIELDS =
            Set.of("operationId", "collectionId", "documentId", "type", "baseVersion", "data");
    private final DocumentDataValidator documentData;

    public PushOperationRequest validate(JsonNode raw) {
        UUID id = readUuid(raw.path("operationId"));
        UUID collection = readUuid(raw.path("collectionId"));
        UUID document = readUuid(raw.path("documentId"));
        var type = operationType(raw.path("type"));
        if (!raw.isObject() || id == null || collection == null || document == null || type == null
                || raw.properties().stream().anyMatch(field -> !FIELDS.contains(field.getKey()))) {
            throw new InvalidOperation(id, SyncErrorCode.INVALID_OPERATION);
        }
        JsonNode version = raw.get("baseVersion");
        boolean absentVersion = version == null || version.isNull();
        if (type == OperationType.CREATE ? !absentVersion
                : absentVersion || !version.isIntegralNumber() || !version.canConvertToLong() || version.longValue() < 0) {
            throw new InvalidOperation(id, SyncErrorCode.INVALID_BASE_VERSION);
        }
        JsonNode data = raw.get("data");
        if (type == OperationType.DELETE) {
            if (data != null && !data.isNull()) {
                throw new InvalidOperation(id, SyncErrorCode.INVALID_PAYLOAD);
            }
            data = null;
        } else {
            try {
                documentData.validate(data);
            } catch (InvalidDocumentException ex) {
                throw new InvalidOperation(id, SyncErrorCode.INVALID_PAYLOAD);
            }
        }
        return new PushOperationRequest(id, collection, document, type,
                absentVersion ? null : version.longValue(), data);
    }

    public static UUID readUuid(JsonNode value) {
        if (!value.isTextual()) {
            return null;
        }
        try {
            UUID id = UUID.fromString(value.textValue());
            return id.toString().equalsIgnoreCase(value.textValue()) ? id : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private OperationType operationType(JsonNode value) {
        if (!value.isTextual()) {
            return null;
        }
        try {
            return OperationType.valueOf(value.textValue());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public static final class InvalidOperation extends RuntimeException {
        private final UUID operationId;
        private final SyncErrorCode code;

        InvalidOperation(UUID operationId, SyncErrorCode code) {
            super(code.name());
            this.operationId = operationId;
            this.code = code;
        }

        public UUID operationId() { return operationId; }
        public SyncErrorCode code() { return code; }
    }
}
