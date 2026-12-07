package com.datasync.sync.changelog;

import com.datasync.observability.metrics.ChangeLogMetrics;
import io.micrometer.observation.annotation.Observed;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CursorAllocationService {
    private final JdbcTemplate jdbc;
    private final ChangeLogMetrics metrics;

    @Observed(name = "datasync.cursor.allocate")
    @Transactional(propagation = Propagation.MANDATORY)
    public long allocate(UUID projectId) {
        var measurement = metrics.startCursor();
        try {
            long cursor = jdbc.queryForObject("""
                    UPDATE project_sync_state SET last_cursor = last_cursor + 1
                    WHERE project_id = ? RETURNING last_cursor
                    """, Long.class, projectId);
            metrics.cursorAllocated(measurement);
            return cursor;
        } catch (RuntimeException failure) {
            metrics.cursorFailed(measurement);
            throw failure;
        }
    }
}
