package com.datasync.observability.metrics;

import com.datasync.conflict.ConflictStatus;
import com.datasync.conflict.SyncConflictRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Refreshes the pending-conflict gauge at a bounded interval. Prometheus
 * scrapes do not trigger a database count.
 */
@Component
@RequiredArgsConstructor
public class ConflictPendingGauge {
    private final SyncConflictRepository conflicts;
    private final ConflictMetrics metrics;

    @EventListener(ApplicationReadyEvent.class)
    public void initialize() {
        refresh();
    }

    @Scheduled(fixedDelayString = "${datasync.observability.conflicts.refresh-interval:30s}")
    public void refresh() {
        metrics.updatePending(conflicts.countByStatus(ConflictStatus.PENDING));
    }
}
