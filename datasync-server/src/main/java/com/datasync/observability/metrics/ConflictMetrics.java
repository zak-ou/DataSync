package com.datasync.observability.metrics;

import com.datasync.conflict.ConflictType;
import com.datasync.conflict.ResolutionStrategy;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

@Component
public class ConflictMetrics {
    private final MeterRegistry registry;
    private final Counter dismissed;
    private final ConcurrentHashMap<String, Timer> resolutionTimers = new ConcurrentHashMap<>();
    private final AtomicLong pending = new AtomicLong();

    public ConflictMetrics(MeterRegistry registry) {
        this.registry = registry;
        dismissed = Counter.builder("datasync.conflicts.dismissed")
                .description("Conflicts dismissed by an operator").register(registry);
        Gauge.builder("datasync.conflicts.pending", pending, AtomicLong::get)
                .description("Pending conflicts, refreshed periodically from PostgreSQL").register(registry);
    }

    public void detected(ConflictType type, ResolutionStrategy strategy) {
        registry.counter("datasync.conflicts.detected", "conflict_type", type.name(), "strategy", strategy.name())
                .increment();
    }

    public void resolved(ResolutionStrategy strategy, String resolutionType, String outcome, Duration duration) {
        registry.counter("datasync.conflicts.resolved", "strategy", strategy.name(), "resolution_type", resolutionType,
                "outcome", outcome).increment();
        resolutionTimers.computeIfAbsent(strategy.name() + "|" + resolutionType,
                key -> Timer.builder("datasync.conflicts.resolution.duration")
                        .description("Conflict resolution duration")
                        .tags("strategy", strategy.name(), "resolution_type", resolutionType)
                        .publishPercentileHistogram()
                        .serviceLevelObjectives(Duration.ofMillis(10), Duration.ofMillis(50), Duration.ofMillis(100),
                                Duration.ofMillis(250), Duration.ofMillis(500), Duration.ofSeconds(1))
                        .register(registry)).record(duration);
    }

    public void dismissed() {
        dismissed.increment();
    }

    public void updatePending(long value) {
        pending.set(Math.max(0, value));
    }
}
