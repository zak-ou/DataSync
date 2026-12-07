package com.datasync.conflict;

import org.springframework.stereotype.Component;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class FieldLevelMergeStrategy implements ConflictResolutionStrategy {
    private final ThreeWayMergeService merge;
    @Override
    public ResolutionStrategy getType() {
        return ResolutionStrategy.FIELD_LEVEL_MERGE;
    }

    @Override
    public ConflictResolutionResult resolve(ConflictContext context) {
        if (context.type() != ConflictType.UPDATE_UPDATE || context.base() == null) {
            return ConflictResolutionResult.decision(ResolutionDecision.REQUIRE_MANUAL, null, "MANUAL_REVIEW");
        }
        var result = merge.merge(context.base(), context.server(), context.client());
        return result.fields().isEmpty()
                ? ConflictResolutionResult.decision(ResolutionDecision.APPLY_MERGED, result.snapshot(), "MERGED")
                : new ConflictResolutionResult(ResolutionDecision.REQUIRE_MANUAL, null, result.fields(), "OVERLAPPING_CHANGES");
    }
}
