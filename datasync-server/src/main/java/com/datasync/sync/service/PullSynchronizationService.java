package com.datasync.sync.service;

import com.datasync.device.repository.DeviceRepository;
import com.datasync.observability.metrics.PullMetrics;
import com.datasync.project.service.ProjectAccessService;
import com.datasync.sync.changelog.ProjectSyncStateRepository;
import com.datasync.sync.dto.ChangeResponse;
import com.datasync.sync.dto.PullRequest;
import com.datasync.sync.dto.PullResponse;
import com.datasync.sync.mapper.ChangeResponseMapper;
import com.datasync.sync.repository.ChangeLogRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import io.micrometer.observation.annotation.Observed;
import static com.datasync.security.authorization.Permission.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Slf4j
public class PullSynchronizationService {
    private static final int READ_CHUNK = 16;
    private static final int EVENT_BYTES_LIMIT = 4 * 1024 * 1024;
    private final ProjectAccessService projects;
    private final DeviceRepository devices;
    private final ProjectSyncStateRepository states;
    private final ChangeLogRepository changes;
    private final ObjectMapper json;
    private final PullMetrics metrics;

    @Observed(name = "datasync.sync.pull")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, timeout = 15)
    public PullResponse pull(UUID projectId, PullRequest request) {
        var measurement = metrics.start();
        PullResponse response = null;
        try {
            response = perform(projectId, request);
            return response;
        } finally {
            metrics.finish(measurement, response);
        }
    }

    private PullResponse perform(UUID projectId, PullRequest request) {
        long started = System.nanoTime();
        projects.requireSyncDevice(projectId, request.deviceId(), SYNC_PULL);
        if (!devices.existsByIdAndProjectId(request.deviceId(), projectId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Device not found");
        }
        long latest = states.findById(projectId).orElseThrow().getLastCursor();
        if (request.cursor() > latest) {
            var error = new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The provided cursor exceeds the current project cursor.");
            error.getBody().setProperty("errorCode", "CURSOR_AHEAD_OF_SERVER");
            throw error;
        }
        if (request.cursor() == latest) {
            return response(projectId, request, request.cursor(), false, List.of(), started);
        }

        long next = request.cursor();
        long bytes = 0;
        var page = new ArrayList<ChangeResponse>();
        while (true) {
            int size = Math.min(READ_CHUNK, request.limit() - page.size());
            var slice = changes.findByProjectIdAndCursorGreaterThanOrderByCursorAsc(
                    projectId, next, PageRequest.of(0, size));
            for (var entry : slice) {
                var mapped = ChangeResponseMapper.toResponse(entry);
                bytes += encodedSize(mapped) + 1L;
                if (!page.isEmpty() && bytes > EVENT_BYTES_LIMIT) {
                    return response(projectId, request, next, true, page, started);
                }
                page.add(mapped);
                next = mapped.cursor();
            }
            if (!slice.hasNext() || page.size() == request.limit()) {
                return response(projectId, request, next, slice.hasNext(), page, started);
            }
        }
    }

    private int encodedSize(ChangeResponse change) {
        try {
            return json.writeValueAsBytes(change).length;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize journal entry", e);
        }
    }

    private PullResponse response(UUID project, PullRequest request, long next, boolean more,
            List<ChangeResponse> page, long started) {
        log.debug("Pull project={} device={} cursor={} nextCursor={} count={} hasMore={} elapsedMs={}",
                project, request.deviceId(), request.cursor(), next, page.size(), more,
                (System.nanoTime() - started) / 1_000_000);
        return new PullResponse(project, request.cursor(), next, more, page.size(), List.copyOf(page));
    }
}
