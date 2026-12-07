package com.datasync.observability.metrics;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ChangeLogMetricsTest {
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final ChangeLogMetrics metrics = new ChangeLogMetrics(registry);

    @Test
    void recordsCommittedEventsAndCursorFailures() {
        var append = metrics.startAppend();
        metrics.eventCreated(append);

        var success = metrics.startCursor();
        metrics.cursorAllocated(success);
        var failure = metrics.startCursor();
        metrics.cursorFailed(failure);

        assertThat(registry.get("datasync.changelog.events.created").counter().count()).isOne();
        assertThat(registry.get("datasync.changelog.append.duration").timer().count()).isOne();
        assertThat(registry.get("datasync.changelog.cursor.allocation.duration").timer().count()).isEqualTo(2);
        assertThat(registry.get("datasync.changelog.cursor.allocation.failures").counter().count()).isOne();
    }
}
