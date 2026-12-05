package com.datasync.sync.repository;

import com.datasync.collection.entity.SyncCollection;
import com.datasync.project.entity.Project;
import com.datasync.support.RepositoryTest;
import com.datasync.sync.entity.ChangeLog;
import com.datasync.sync.enums.OperationType;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChangeLogRepositoryTest extends RepositoryTest {

    @Autowired
    private ChangeLogRepository repository;

    private ChangeLog change(long cursor, Project project, SyncCollection collection) {
        return new ChangeLog(cursor, project, collection, UUID.randomUUID(), OperationType.DELETE, null, 1L);
    }

    @Test
    void readsBoundedSlicesAfterExclusiveProjectCursor() {
        var project = fixtures.project();
        var collection = fixtures.collection(project);
        for (long cursor : new long[] {4, 1, 5, 3, 2}) {
            repository.save(change(cursor, project, collection));
        }
        var other = fixtures.project();
        repository.save(change(3, other, fixtures.collection(other)));
        reload();
        var batch = PageRequest.of(0, 2);
        var first = repository.findByProjectIdAndCursorGreaterThanOrderByCursorAsc(project.getId(), 2L, batch);
        assertThat(first.getContent()).extracting(ChangeLog::getCursor).containsExactly(3L, 4L);
        assertThat(first.hasNext()).isTrue();
        var last = repository.findByProjectIdAndCursorGreaterThanOrderByCursorAsc(project.getId(), 4L, batch);
        assertThat(last.getContent()).extracting(ChangeLog::getCursor).containsExactly(5L);
        assertThat(last.hasNext()).isFalse();
        assertThat(repository.findByProjectIdAndCursorGreaterThanOrderByCursorAsc(project.getId(), 5L, batch)).isEmpty();
        assertThat(repository.findFirstByProjectIdOrderByCursorDesc(project.getId()).orElseThrow().getCursor())
                .isEqualTo(5L);
    }

    @Test
    void rejectsDuplicateProjectCursor() {
        var p = fixtures.project();
        var c = fixtures.collection(p);
        repository.saveAndFlush(change(1, p, c));
        assertThatThrownBy(() -> repository.saveAndFlush(change(1, p, c)))
                .isInstanceOf(DataIntegrityViolationException.class).hasStackTraceContaining("uk_change_log_project_cursor");
    }

    @Test
    void rejectsForeignCollection() {
        var p = fixtures.project();
        var c = fixtures.collection(fixtures.project());
        assertThatThrownBy(() -> repository.saveAndFlush(change(1, p, c)))
                .isInstanceOf(DataIntegrityViolationException.class).hasStackTraceContaining("fk_change_log_collection_project");
    }
}
