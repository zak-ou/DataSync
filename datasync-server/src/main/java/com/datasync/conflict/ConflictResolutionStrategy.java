package com.datasync.conflict;

public interface ConflictResolutionStrategy {
    ResolutionStrategy getType();
    ConflictResolutionResult resolve(ConflictContext context);
}
