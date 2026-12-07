package com.datasync.sync.service;

import com.datasync.collection.entity.SyncCollection;
import com.datasync.device.repository.DeviceRepository;
import com.datasync.observability.metrics.PullMetrics;
import com.datasync.project.service.ProjectAccessService;
import com.datasync.sync.changelog.ProjectSyncState;
import com.datasync.sync.changelog.ProjectSyncStateRepository;
import com.datasync.sync.dto.PullRequest;
import com.datasync.sync.entity.ChangeLog;
import com.datasync.sync.enums.OperationType;
import com.datasync.sync.repository.ChangeLogRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PullSynchronizationServiceTest {
    private final ProjectAccessService projects = mock(ProjectAccessService.class);
    private final DeviceRepository devices = mock(DeviceRepository.class);
    private final ProjectSyncStateRepository states = mock(ProjectSyncStateRepository.class);
    private final ChangeLogRepository changes = mock(ChangeLogRepository.class);
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final PullSynchronizationService service = new PullSynchronizationService(projects, devices, states, changes, json,
            new PullMetrics(new SimpleMeterRegistry()));
    private final UUID project = UUID.randomUUID();
    private final UUID device = UUID.randomUUID();

    @Test
    void keepsLongCursorExactAndUsesSliceForLastPage() {
        long previous = 9_007_199_254_740_992L;
        long cursor = previous + 1;
        allow(cursor);
        var collection = mock(SyncCollection.class);
        when(collection.getId()).thenReturn(UUID.randomUUID());
        var event = mock(ChangeLog.class);
        when(event.getCursor()).thenReturn(cursor);
        when(event.getVersion()).thenReturn(2L);
        when(event.getCollection()).thenReturn(collection);
        when(event.getDocumentId()).thenReturn(UUID.randomUUID());
        when(event.getOperationType()).thenReturn(OperationType.DELETE);
        when(event.getCreatedAt()).thenReturn(Instant.EPOCH);
        when(changes.findByProjectIdAndCursorGreaterThanOrderByCursorAsc(project, previous, PageRequest.of(0, 1)))
                .thenReturn(new SliceImpl<>(List.of(event), PageRequest.of(0, 1), false));

        var response = service.pull(project, new PullRequest(device, previous, 1));
        assertThat(response.hasMore()).isFalse();
        assertThat(response.nextCursor()).isEqualTo(cursor);
        assertThat(response.changes().getFirst().snapshot()).isNull();
        verify(event, never()).getSnapshot();
    }

    @Test
    void rejectsFutureCursorWithoutReadingTheJournal() {
        allow(10);
        assertThatThrownBy(() -> service.pull(project, new PullRequest(device, 11, 100)))
                .isInstanceOfSatisfying(ResponseStatusException.class, error ->
                        assertThat(error.getBody().getProperties()).containsEntry("errorCode", "CURSOR_AHEAD_OF_SERVER"));
        verifyNoInteractions(changes);
    }

    @Test
    void rejectsInvalidPullRequestLimitsBeforeUse() {
        assertThatIllegalArgumentException().isThrownBy(() -> new PullRequest(device, -1, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new PullRequest(device, 0, 501));
        assertThatIllegalArgumentException().isThrownBy(() -> new PullRequest(null, 0, 1));
    }

    private void allow(long cursor) {
        when(devices.existsByIdAndProjectId(device, project)).thenReturn(true);
        var state = mock(ProjectSyncState.class);
        when(state.getLastCursor()).thenReturn(cursor);
        when(states.findById(project)).thenReturn(Optional.of(state));
    }
}
