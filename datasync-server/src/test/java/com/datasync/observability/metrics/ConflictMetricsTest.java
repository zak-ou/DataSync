package com.datasync.observability.metrics;

import com.datasync.conflict.ConflictType;
import com.datasync.conflict.ResolutionStrategy;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConflictMetricsTest {
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final ConflictMetrics metrics = new ConflictMetrics(registry);

    @Test
    void tracksPendingDetectedAndResolvedConflicts() {
        metrics.updatePending(7);
        metrics.detected(ConflictType.UPDATE_UPDATE, ResolutionStrategy.MANUAL);
        metrics.resolved(ResolutionStrategy.MANUAL, "MANUAL", "USE_SERVER", Duration.ofMillis(4));
        metrics.dismissed();

        assertThat(registry.get("datasync.conflicts.pending").gauge().value()).isEqualTo(7);
        assertThat(registry.get("datasync.conflicts.detected")
                .tag("conflict_type", "UPDATE_UPDATE").tag("strategy", "MANUAL")
                .counter().count()).isOne();
        assertThat(registry.get("datasync.conflicts.resolved")
                .tag("strategy", "MANUAL").tag("resolution_type", "MANUAL").tag("outcome", "USE_SERVER")
                .counter().count()).isOne();
        assertThat(registry.get("datasync.conflicts.resolution.duration")
                .tag("strategy", "MANUAL").tag("resolution_type", "MANUAL").timer().count()).isOne();
        assertThat(registry.get("datasync.conflicts.dismissed").counter().count()).isOne();
    }

    @Test
    void neverPublishesANegativePendingCount() {
        metrics.updatePending(-2);
        assertThat(registry.get("datasync.conflicts.pending").gauge().value()).isZero();
    }
}
