package com.datasync.conflict;

import org.springframework.stereotype.Component;

@Component
public class ManualResolutionStrategy implements ConflictResolutionStrategy {
    @Override
    public ResolutionStrategy getType() {
        return ResolutionStrategy.MANUAL;
    }

    @Override
    public ConflictResolutionResult resolve(ConflictContext context) {
        return ConflictResolutionResult.decision(ResolutionDecision.REQUIRE_MANUAL, null, "MANUAL_REVIEW");
    }
}
