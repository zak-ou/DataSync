package com.datasync.sync.changelog;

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

    @Transactional(propagation = Propagation.MANDATORY)
    public long allocate(UUID projectId) {
        return jdbc.queryForObject("""
                UPDATE project_sync_state SET last_cursor = last_cursor + 1
                WHERE project_id = ? RETURNING last_cursor
                """, Long.class, projectId);
    }
}
