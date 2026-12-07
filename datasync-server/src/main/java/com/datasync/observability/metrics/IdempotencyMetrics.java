package com.datasync.observability.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import org.springframework.stereotype.Component;

@Component
public class IdempotencyMetrics {
    private final MeterRegistry registry;
    private final Counter replays;
    private final Counter newOperations;
    private final Counter fingerprintMismatches;
    private final Timer claimDuration;

    public IdempotencyMetrics(MeterRegistry registry) {
        this.registry = registry;
        replays = Counter.builder("datasync.idempotency.replays")
                .description("Durable operation results replayed without a new mutation").register(registry);
        newOperations = Counter.builder("datasync.idempotency.new.operations")
                .description("New operation identifiers that committed a journal reservation").register(registry);
        fingerprintMismatches = Counter.builder("datasync.idempotency.fingerprint.mismatches")
                .description("Operation identifier reuse with a different request fingerprint").register(registry);
        claimDuration = Timer.builder("datasync.idempotency.claim.duration")
                .description("Duration of operation reservation or replay lookup")
                .publishPercentileHistogram()
                .serviceLevelObjectives(Duration.ofMillis(10), Duration.ofMillis(50), Duration.ofMillis(100),
                        Duration.ofMillis(250), Duration.ofMillis(500), Duration.ofSeconds(1))
                .register(registry);
    }

    public Timer.Sample startClaim() {
        return Timer.start(registry);
    }

    public void finishClaim(Timer.Sample sample) {
        sample.stop(claimDuration);
    }

    public void replay() {
        replays.increment();
    }

    public void newOperation() {
        newOperations.increment();
    }

    public void fingerprintMismatch() {
        fingerprintMismatches.increment();
    }
}
