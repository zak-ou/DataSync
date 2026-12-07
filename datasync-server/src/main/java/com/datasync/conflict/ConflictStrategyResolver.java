package com.datasync.conflict;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class ConflictStrategyResolver {
    private final Map<ResolutionStrategy, ConflictResolutionStrategy> strategies;

    public ConflictStrategyResolver(List<ConflictResolutionStrategy> available) {
        var index = new EnumMap<ResolutionStrategy, ConflictResolutionStrategy>(ResolutionStrategy.class);
        for (var strategy : available) {
            if (index.putIfAbsent(strategy.getType(), strategy) != null) {
                throw new IllegalStateException("Duplicate conflict strategy " + strategy.getType());
            }
        }
        if (index.size() != ResolutionStrategy.values().length) {
            throw new IllegalStateException("Missing conflict resolution strategy");
        }
        strategies = Map.copyOf(index);
    }

    public ConflictResolutionResult resolve(ResolutionStrategy strategy, ConflictContext context) {
        return strategies.get(strategy).resolve(context);
    }
}
