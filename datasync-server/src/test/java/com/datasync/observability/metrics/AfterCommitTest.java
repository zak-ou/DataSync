package com.datasync.observability.metrics;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class AfterCommitTest {
    @AfterEach
    void cleanup() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @Test
    void runsImmediatelyOutsideATransaction() {
        var runs = new AtomicInteger();
        AfterCommit.run(runs::incrementAndGet);
        assertThat(runs).hasValue(1);
    }

    @Test
    void defersUntilTheTransactionCommits() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        var runs = new AtomicInteger();

        AfterCommit.run(runs::incrementAndGet);
        assertThat(runs).hasValue(0);

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit);
        assertThat(runs).hasValue(1);
    }

    @Test
    void anObservabilityFailureIsNeverPropagated() {
        assertThatCode(() -> AfterCommit.run(() -> {
            throw new IllegalStateException("sensitive failure detail");
        })).doesNotThrowAnyException();
    }
}
