package com.datasync.conflict;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ConflictPushResult(UUID conflictId, Long baseVersion, long serverVersion, Resolution resolution) {
    public record Resolution(ResolutionStrategy strategy, ConflictStatus status, ResolutionDecision decision) {}
}
