package com.datasync.conflict;

import org.springframework.stereotype.Component;

@Component
public class ServerWinsStrategy implements ConflictResolutionStrategy {
    @Override
    public ResolutionStrategy getType() {
        return ResolutionStrategy.SERVER_WINS;
    }

    @Override
    public ConflictResolutionResult resolve(ConflictContext context) {
        return ConflictResolutionResult.decision(ResolutionDecision.KEEP_SERVER, context.server(), "SERVER_WINS");
    }
}
