package com.datasync.sync.changelog;

import com.datasync.collection.entity.SyncCollection;
import com.datasync.document.entity.Document;
import com.datasync.observability.metrics.ChangeLogMetrics;
import com.datasync.project.entity.Project;
import com.datasync.sync.entity.ChangeLog;
import com.datasync.sync.enums.OperationType;
import com.datasync.sync.repository.ChangeLogRepository;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ChangeLogServiceTest {
    private final CursorAllocationService cursors = mock(CursorAllocationService.class);
    private final ChangeLogRepository changes = mock(ChangeLogRepository.class);
    private final ChangeLogService service = new ChangeLogService(cursors, changes,
            new ChangeLogMetrics(new SimpleMeterRegistry()));

    @Test
    void snapshotsAreIndependentAndDeleteCarriesNoData() {
        var document = mock(Document.class);
        var collection = mock(SyncCollection.class);
        var project = mock(Project.class);
        UUID projectId = UUID.randomUUID();
        var data = JsonNodeFactory.instance.objectNode().put("stock", 1);
        when(document.getCollection()).thenReturn(collection);
        when(collection.getProject()).thenReturn(project);
        when(project.getId()).thenReturn(projectId);
        when(document.getId()).thenReturn(UUID.randomUUID());
        when(document.getData()).thenReturn(data);
        when(document.getVersion()).thenReturn(0L);
        when(cursors.allocate(projectId)).thenReturn(1L, 2L);

        service.appendIfChanged(document, OperationType.CREATE, null, UUID.randomUUID());
        data.put("stock", 2);
        when(document.getVersion()).thenReturn(2L);
        service.appendIfChanged(document, OperationType.DELETE, 1L, UUID.randomUUID());

        var event = ArgumentCaptor.forClass(ChangeLog.class);
        verify(changes, times(2)).saveAndFlush(event.capture());
        var created = event.getAllValues().getFirst();
        assertThat(created.getSnapshot().get("stock").intValue()).isOne();
        assertThat(event.getAllValues().getLast().getSnapshot()).isNull();
        assertThat(event.getAllValues()).extracting(ChangeLog::getCursor).containsExactly(1L, 2L);
    }

    @Test
    void unchangedUpdateDoesNotAllocateOrWrite() {
        var document = mock(Document.class);
        when(document.getVersion()).thenReturn(3L);
        service.appendIfChanged(document, OperationType.UPDATE, 3L, UUID.randomUUID());
        verifyNoInteractions(cursors, changes);
    }
}
