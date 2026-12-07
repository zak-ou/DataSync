package com.datasync.observability.metrics;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyMetricsTest {
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final IdempotencyMetrics metrics = new IdempotencyMetrics(registry);

    @Test
    void separatesNewWorkReplaysAndFingerprintMismatches() {
        metrics.newOperation();
        metrics.replay();
        metrics.replay();
        metrics.fingerprintMismatch();

        var claim = metrics.startClaim();
        metrics.finishClaim(claim);

        assertThat(registry.get("datasync.idempotency.new.operations").counter().count()).isOne();
        assertThat(registry.get("datasync.idempotency.replays").counter().count()).isEqualTo(2);
        assertThat(registry.get("datasync.idempotency.fingerprint.mismatches").counter().count()).isOne();
        assertThat(registry.get("datasync.idempotency.claim.duration").timer().count()).isOne();
    }
}
