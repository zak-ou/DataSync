package com.datasync.conflict;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;

public record ConflictResponse(@JsonUnwrapped ConflictSummary summary, boolean serverDeleted, Boolean baseDeleted,
        JsonNode baseSnapshot, JsonNode serverSnapshot, JsonNode clientSnapshot, JsonNode conflictingFields,
        JsonNode resolvedSnapshot, Long resolvedVersion, String resolutionReason, UUID resolvedBy, Instant resolvedAt) {
    static ConflictResponse of(SyncConflict row) {
        return new ConflictResponse(ConflictSummary.of(row), row.isServerDeleted(), row.getBaseDeleted(),
                row.getBaseSnapshot(), row.getServerSnapshot(), row.getClientSnapshot(), row.getConflictingFields(),
                row.getResolvedSnapshot(), row.getResolvedVersion(), row.getResolutionReason(), row.getResolvedBy(),
                row.getResolvedAt());
    }
}
