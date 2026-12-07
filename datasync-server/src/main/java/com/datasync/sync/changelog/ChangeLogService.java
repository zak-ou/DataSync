package com.datasync.sync.changelog;

import com.datasync.document.entity.Document;
import com.datasync.observability.metrics.AfterCommit;
import com.datasync.observability.metrics.ChangeLogMetrics;
import com.datasync.sync.entity.ChangeLog;
import com.datasync.sync.enums.OperationType;
import com.datasync.sync.repository.ChangeLogRepository;
import java.util.Objects;
import io.micrometer.observation.annotation.Observed;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChangeLogService {
    private final CursorAllocationService cursors;
    private final ChangeLogRepository changes;
    private final ChangeLogMetrics metrics;

    @Observed(name = "datasync.changelog.append")
    @Transactional(propagation = Propagation.MANDATORY)
    public void appendIfChanged(Document document, OperationType type, Long baseVersion, UUID operationId) {
        if (type == OperationType.UPDATE && Objects.equals(document.getVersion(), baseVersion)) {
            return;
        }
        var measurement = metrics.startAppend();
        var collection = document.getCollection();
        var project = collection.getProject();
        long start = System.nanoTime();
        long cursor = cursors.allocate(project.getId());
        long allocationMs = (System.nanoTime() - start) / 1_000_000;
        changes.saveAndFlush(new ChangeLog(cursor, project, collection, document.getId(), type,
                type == OperationType.DELETE ? null : document.getData(), document.getVersion()));
        AfterCommit.run(() -> metrics.eventCreated(measurement));
        log.debug("Change staged project={} collection={} document={} operation={} cursor={} type={} version={} allocationMs={}",
                project.getId(), collection.getId(), document.getId(), operationId, cursor, type,
                document.getVersion(), allocationMs);
    }
}
