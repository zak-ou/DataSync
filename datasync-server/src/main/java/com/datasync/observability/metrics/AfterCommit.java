package com.datasync.observability.metrics;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Runs a metric update only after the current transaction commits. Metrics are
 * best effort: an observability failure never fails or rolls back business work.
 */
public final class AfterCommit {
    private static final Logger log = LoggerFactory.getLogger(AfterCommit.class);

    private AfterCommit() {}

    public static void run(Runnable action) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    safeRun(action);
                }
            });
        } else {
            safeRun(action);
        }
    }

    private static void safeRun(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException failure) {
            log.warn("Observability update failed type={}", failure.getClass().getSimpleName());
        }
    }
}
