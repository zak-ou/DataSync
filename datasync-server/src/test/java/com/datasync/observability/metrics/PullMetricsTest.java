package com.datasync.observability.metrics;

import com.datasync.sync.dto.PullResponse;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PullMetricsTest {
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final PullMetrics metrics = new PullMetrics(registry);

    @Test
    void recordsPagesAndEmptyResponses() {
        var measurement = metrics.start();
        metrics.finish(measurement, new PullResponse(UUID.randomUUID(), 0, 2, false, 2, List.of()));

        assertThat(registry.get("datasync.sync.pull.inflight").gauge().value()).isZero();
        assertThat(registry.get("datasync.sync.pull.requests").counter().count()).isOne();
        assertThat(registry.get("datasync.sync.pull.events").counter().count()).isEqualTo(2);
        assertThat(registry.get("datasync.sync.pull.batch.size").summary().totalAmount()).isEqualTo(2);
        assertThat(registry.get("datasync.sync.pull.empty.responses").counter().count()).isZero();

        var empty = metrics.start();
        metrics.finish(empty, new PullResponse(UUID.randomUUID(), 2, 2, false, 0, List.of()));
        assertThat(registry.get("datasync.sync.pull.empty.responses").counter().count()).isOne();
    }

    @Test
    void toleratesAFailedRequestWithoutAResponse() {
        metrics.finish(metrics.start(), null);
        assertThat(registry.get("datasync.sync.pull.requests").counter().count()).isOne();
        assertThat(registry.get("datasync.sync.pull.duration").timer().count()).isOne();
        assertThat(registry.get("datasync.sync.pull.inflight").gauge().value()).isZero();
    }
}
