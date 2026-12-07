package com.datasync.observability.metrics;

import com.datasync.sync.enums.PushResultStatus;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PushMetricsTest {
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final PushMetrics metrics = new PushMetrics(registry);

    @Test
    void recordsBoundedOperationOutcomesAndBatchShape() {
        var measurement = metrics.start();
        assertThat(registry.get("datasync.sync.push.inflight").gauge().value()).isOne();

        metrics.operation("CREATE", PushResultStatus.APPLIED, false);
        metrics.operation("UPDATE", PushResultStatus.CONFLICT, true);
        metrics.operation("DROP TABLE", PushResultStatus.REJECTED, false);
        metrics.finish(measurement, 3, 2048);

        assertThat(registry.get("datasync.sync.push.inflight").gauge().value()).isZero();
        assertThat(registry.get("datasync.sync.push.requests").counter().count()).isOne();
        assertThat(registry.get("datasync.sync.push.duration").timer().count()).isOne();
        assertThat(registry.get("datasync.sync.push.batch.size").summary().totalAmount()).isEqualTo(3);
        assertThat(registry.get("datasync.sync.push.request.size").summary().totalAmount()).isEqualTo(2048);
        assertThat(registry.get("datasync.sync.push.operations")
                .tag("type", "CREATE").tag("outcome", "APPLIED").tag("replayed", "false")
                .counter().count()).isOne();
        assertThat(registry.get("datasync.sync.push.operations")
                .tag("type", "UPDATE").tag("outcome", "CONFLICT").tag("replayed", "true")
                .counter().count()).isOne();
        assertThat(registry.get("datasync.sync.push.operations")
                .tag("type", "UNKNOWN").counter().count()).isOne();
    }
}
