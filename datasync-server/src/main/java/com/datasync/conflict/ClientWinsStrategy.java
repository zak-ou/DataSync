package com.datasync.conflict;

import org.springframework.stereotype.Component;

@Component
public class ClientWinsStrategy implements ConflictResolutionStrategy {
    @Override
    public ResolutionStrategy getType() {
        return ResolutionStrategy.CLIENT_WINS;
    }

    @Override
    public ConflictResolutionResult resolve(ConflictContext context) {
        return clientUpdate(context);
    }

    static ConflictResolutionResult clientUpdate(ConflictContext context) {
        return context.type() == ConflictType.UPDATE_UPDATE
                ? ConflictResolutionResult.decision(ResolutionDecision.APPLY_CLIENT, context.client(), "CLIENT_UPDATE")
                : ConflictResolutionResult.decision(ResolutionDecision.REQUIRE_MANUAL, null, "MANUAL_REVIEW");
    }
}
