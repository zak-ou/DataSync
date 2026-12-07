package com.datasync.conflict;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

public record ConflictResolutionResult(ResolutionDecision decision, JsonNode snapshot, List<String> fields,
        String reason) {
    static ConflictResolutionResult decision(ResolutionDecision decision, JsonNode snapshot, String reason) {
        return new ConflictResolutionResult(decision, snapshot, List.of(), reason);
    }
}
