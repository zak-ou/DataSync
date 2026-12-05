package com.datasync.sync.repository;

import com.datasync.support.RepositoryTest;
import com.datasync.sync.entity.SyncOperation;
import com.datasync.sync.enums.OperationStatus;
import com.datasync.sync.enums.OperationType;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SyncOperationRepositoryTest extends RepositoryTest {

    @Autowired
    private SyncOperationRepository repository;

    @Test
    void persistsThreeOperationTypesAndScopesPendingWork() {
        var project = fixtures.project();
        var device = fixtures.device(project);
        var collection = fixtures.collection(project);
        var other = fixtures.project();
        var otherDevice = fixtures.device(other);
        var payload = JsonNodeFactory.instance.objectNode().put("quantity", 20);
        var doc = UUID.randomUUID();
        var create = repository.save(new SyncOperation(UUID.randomUUID(), device, collection, doc,
                OperationType.CREATE, payload, null));
        var update = repository.save(new SyncOperation(UUID.randomUUID(), device, collection, doc,
                OperationType.UPDATE, payload, 2L));
        var delete = repository.save(new SyncOperation(UUID.randomUUID(), device, collection, doc,
                OperationType.DELETE, null, 3L));
        repository.save(new SyncOperation(UUID.randomUUID(), otherDevice, fixtures.collection(other), doc,
                OperationType.CREATE, payload, null));
        reload();

        var loaded = repository.findByIdAndProjectId(update.getId(), project.getId()).orElseThrow();
        assertThat(loaded.getPayload()).isEqualTo(payload);
        assertThat(loaded.getBaseVersion()).isEqualTo(2L);
        assertThat(loaded.getResultVersion()).isNull();
        assertThat(repository.findByIdAndProjectId(create.getId(), other.getId())).isEmpty();
        assertThat(repository.findByIdAndProjectIdAndDeviceId(delete.getId(), project.getId(), device.getId()))
                .isPresent();
        assertThat(repository.findByIdAndProjectIdAndDeviceId(delete.getId(), project.getId(), otherDevice.getId()))
                .isEmpty();
        assertThat(repository.countByProjectIdAndStatus(project.getId(), OperationStatus.PENDING)).isEqualTo(3);
        var page = PageRequest.of(0, 5);
        assertThat(repository.findAllByProjectIdAndStatus(project.getId(), OperationStatus.PENDING, page))
                .extracting(SyncOperation::getId).containsExactlyInAnyOrder(create.getId(), update.getId(), delete.getId());
        assertThat(repository.findAllByDeviceIdAndProjectId(device.getId(), other.getId(), page)).isEmpty();
    }

    @Test
    void rejectsRepeatedClientIdentity() {
        var p = fixtures.project();
        var d = fixtures.device(p);
        var c = fixtures.collection(p);
        var id = UUID.randomUUID();
        repository.saveAndFlush(new SyncOperation(id, d, c, UUID.randomUUID(), OperationType.DELETE, null, 0L));
        em.clear();
        assertThatThrownBy(() -> repository.saveAndFlush(
                new SyncOperation(id, d, c, UUID.randomUUID(), OperationType.DELETE, null, 1L)))
                .isInstanceOf(DataIntegrityViolationException.class).hasStackTraceContaining("pk_sync_operations");
    }

    @Test
    void rejectsDeviceAndCollectionFromDifferentProjects() {
        var device = fixtures.device(fixtures.project());
        var collection = fixtures.collection(fixtures.project());
        var operation = new SyncOperation(UUID.randomUUID(), device, collection, UUID.randomUUID(),
                OperationType.DELETE, null, 0L);
        assertThatThrownBy(() -> repository.saveAndFlush(operation))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("fk_sync_operations_collection_project");
    }
}
