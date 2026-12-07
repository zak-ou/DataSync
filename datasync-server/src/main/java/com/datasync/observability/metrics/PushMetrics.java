package com.datasync.observability.metrics;

import com.datasync.sync.enums.PushResultStatus;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

@Component
public class PushMetrics {
    private final MeterRegistry registry;
    private final Counter requests;
    private final Timer duration;
    private final DistributionSummary batchSize;
    private final DistributionSummary requestSize;
    private final AtomicInteger inflight = new AtomicInteger();

    public PushMetrics(MeterRegistry registry) {
        this.registry = registry;
        requests = Counter.builder("datasync.sync.push.requests")
                .description("Push HTTP batches that entered synchronization processing").register(registry);
        duration = Timer.builder("datasync.sync.push.duration")
                .description("Push batch processing duration")
                .publishPercentileHistogram()
                .serviceLevelObjectives(Duration.ofMillis(50), Duration.ofMillis(100), Duration.ofMillis(250),
                        Duration.ofMillis(500), Duration.ofSeconds(1), Duration.ofSeconds(2), Duration.ofSeconds(5))
                .register(registry);
        batchSize = DistributionSummary.builder("datasync.sync.push.batch.size")
                .description("Operations submitted in a Push batch").baseUnit("operations").register(registry);
        requestSize = DistributionSummary.builder("datasync.sync.push.request.size")
                .description("Push request body size").baseUnit("bytes").register(registry);
        Gauge.builder("datasync.sync.push.inflight", inflight, AtomicInteger::get)
                .description("Push batches currently being processed").register(registry);
    }

    public Measurement start() {
        requests.increment();
        inflight.incrementAndGet();
        return new Measurement(Timer.start(registry));
    }

    public void operation(String type, PushResultStatus status, boolean replayed) {
        String safeType = switch (type == null ? "" : type) {
            case "CREATE", "UPDATE", "DELETE" -> type;
            default -> "UNKNOWN";
        };
        registry.counter("datasync.sync.push.operations", "type", safeType, "outcome", status.name(),
                "replayed", Boolean.toString(replayed)).increment();
    }

    public void finish(Measurement measurement, int operationCount, long requestBytes) {
        inflight.decrementAndGet();
        measurement.sample().stop(duration);
        batchSize.record(operationCount);
        if (requestBytes > 0) {
            requestSize.record(requestBytes);
        }
    }

    public record Measurement(Timer.Sample sample) {}
}
