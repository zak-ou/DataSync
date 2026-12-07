package com.datasync.observability.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import org.springframework.stereotype.Component;

@Component
public class ChangeLogMetrics {
    private final MeterRegistry registry;
    private final Counter eventsCreated;
    private final Counter cursorFailures;
    private final Timer appendDuration;
    private final Timer cursorDuration;

    public ChangeLogMetrics(MeterRegistry registry) {
        this.registry = registry;
        eventsCreated = Counter.builder("datasync.changelog.events")
                .description("ChangeLog entries committed with their document mutation").register(registry);
        cursorFailures = Counter.builder("datasync.changelog.cursor.allocation.failures")
                .description("Cursor allocations that failed").register(registry);
        appendDuration = Timer.builder("datasync.changelog.append.duration")
                .description("ChangeLog append duration including cursor allocation")
                .publishPercentileHistogram().serviceLevelObjectives(Duration.ofMillis(10), Duration.ofMillis(50),
                        Duration.ofMillis(100), Duration.ofMillis(250), Duration.ofMillis(500))
                .register(registry);
        cursorDuration = Timer.builder("datasync.changelog.cursor.allocation.duration")
                .description("Project cursor allocation duration")
                .publishPercentileHistogram().serviceLevelObjectives(Duration.ofMillis(5), Duration.ofMillis(10),
                        Duration.ofMillis(25), Duration.ofMillis(50), Duration.ofMillis(100), Duration.ofMillis(250))
                .register(registry);
    }

    public Timer.Sample startAppend() {
        return Timer.start(registry);
    }

    public void eventCreated(Timer.Sample sample) {
        eventsCreated.increment();
        sample.stop(appendDuration);
    }

    public Timer.Sample startCursor() {
        return Timer.start(registry);
    }

    public void cursorAllocated(Timer.Sample sample) {
        sample.stop(cursorDuration);
    }

    public void cursorFailed(Timer.Sample sample) {
        cursorFailures.increment();
        sample.stop(cursorDuration);
    }
}
