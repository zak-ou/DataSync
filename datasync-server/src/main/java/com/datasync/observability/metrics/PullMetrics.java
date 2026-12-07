package com.datasync.observability.metrics;

import com.datasync.sync.dto.PullResponse;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

@Component
public class PullMetrics {
    private final MeterRegistry registry;
    private final Counter requests;
    private final Timer duration;
    private final Counter events;
    private final DistributionSummary batchSize;
    private final Counter emptyResponses;
    private final AtomicInteger inflight = new AtomicInteger();

    public PullMetrics(MeterRegistry registry) {
        this.registry = registry;
        requests = Counter.builder("datasync.sync.pull.requests")
                .description("Pull requests that entered synchronization processing").register(registry);
        duration = Timer.builder("datasync.sync.pull.duration")
                .description("Pull request processing duration")
                .publishPercentileHistogram()
                .serviceLevelObjectives(Duration.ofMillis(25), Duration.ofMillis(50), Duration.ofMillis(100),
                        Duration.ofMillis(300), Duration.ofMillis(500), Duration.ofSeconds(1), Duration.ofSeconds(2))
                .register(registry);
        events = Counter.builder("datasync.sync.pull.events")
                .description("Change events returned by Pull responses").register(registry);
        batchSize = DistributionSummary.builder("datasync.sync.pull.batch.size")
                .description("Events returned in a Pull page").baseUnit("events").register(registry);
        emptyResponses = Counter.builder("datasync.sync.pull.empty.responses")
                .description("Pull responses that returned no change events").register(registry);
        Gauge.builder("datasync.sync.pull.inflight", inflight, AtomicInteger::get)
                .description("Pull requests currently being processed").register(registry);
    }

    public Measurement start() {
        requests.increment();
        inflight.incrementAndGet();
        return new Measurement(Timer.start(registry));
    }

    public void finish(Measurement measurement, PullResponse response) {
        inflight.decrementAndGet();
        measurement.sample().stop(duration);
        if (response != null) {
            events.increment(response.count());
            batchSize.record(response.count());
            if (response.count() == 0) {
                emptyResponses.increment();
            }
        }
    }

    public record Measurement(Timer.Sample sample) {}
}
