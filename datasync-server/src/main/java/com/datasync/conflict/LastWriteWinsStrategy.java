package com.datasync.conflict;

import org.springframework.stereotype.Component;

@Component
public class LastWriteWinsStrategy implements ConflictResolutionStrategy {
    @Override
    public ResolutionStrategy getType() {
        return ResolutionStrategy.LAST_WRITE_WINS;
    }

    @Override
    public ConflictResolutionResult resolve(ConflictContext context) {
        return ClientWinsStrategy.clientUpdate(context);
    }
}
