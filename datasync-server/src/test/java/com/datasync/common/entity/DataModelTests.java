package com.datasync.common.entity;

import com.datasync.collection.entity.SyncCollection;
import com.datasync.device.entity.Device;
import com.datasync.device.enums.DevicePlatform;
import com.datasync.document.entity.Document;
import com.datasync.project.entity.Project;
import com.datasync.sync.entity.ChangeLog;
import com.datasync.sync.entity.SyncOperation;
import com.datasync.sync.enums.OperationStatus;
import com.datasync.sync.enums.OperationType;
import com.datasync.user.entity.User;
import com.datasync.user.enums.UserRole;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DataModelTests {

    private final User owner = new User("Alex", "alex@example.org", "encoded-hash");
    private final Project project = new Project("Inventory", null, owner);
    private final SyncCollection collection = new SyncCollection("products", project);
    private final Device device = new Device("Scanner", DevicePlatform.ANDROID, project, owner);
    private final UUID documentId = UUID.randomUUID();
    private final ObjectNode data = JsonNodeFactory.instance.objectNode().put("quantity", 7);

    @Test
    void createsProjectAndDeviceWithInitialDefaults() {
        assertThat(owner.getRole()).isEqualTo(UserRole.USER);
        assertThat(project.getOwner()).isSameAs(owner);
        assertThat(collection.getProject()).isSameAs(project);
        assertThat(device.getProject()).isSameAs(project);
        assertThat(device.getRegisteredBy()).isSameAs(owner);
        assertThat(device.getLastSyncAt()).isNull();
    }

    @Test
    void createsLiveDocumentWithClientIdentityAndStructuredData() {
        Document document = new Document(documentId, collection, data);
        assertThat(document.getId()).isEqualTo(documentId);
        assertThat(document.getData().path("quantity").intValue()).isEqualTo(7);
        assertThat(document.isDeleted()).isFalse();
        assertThat(document.getVersion()).isNull();
    }

    @Test
    void queuesOperationBeforeTargetDocumentExists() {
        UUID operationId = UUID.randomUUID();
        SyncOperation operation = new SyncOperation(operationId, device, collection, documentId,
                OperationType.CREATE, data, null);
        assertThat(operation.getId()).isEqualTo(operationId);
        assertThat(operation.getDocumentId()).isEqualTo(documentId);
        assertThat(operation.getStatus()).isEqualTo(OperationStatus.PENDING);
        assertThat(operation.getBaseVersion()).isNull();
        assertThat(operation.getResultVersion()).isNull();
        assertThat(operation.getProcessedAt()).isNull();
    }

    @Test
    void keepsSnapshotIndependentOfMutableJsonObjects() {
        ChangeLog change = new ChangeLog(42L, project, collection, documentId, OperationType.UPDATE, data, 3L);
        data.put("quantity", 9);
        ((ObjectNode) change.getSnapshot()).put("quantity", 11);
        assertThat(change.getSnapshot().path("quantity").intValue()).isEqualTo(7);
        assertThat(change.getCursor()).isEqualTo(42L);
        assertThat(change.getVersion()).isEqualTo(3L);
    }

    @Test
    void maintainsServerAuditTimesAcrossLifecycleCallbacks() {
        AuditableEntity entity = project;
        entity.onCreate();
        Instant created = entity.getCreatedAt();
        assertThat(created).isNotNull().isEqualTo(entity.getUpdatedAt());
        entity.onUpdate();
        assertThat(entity.getCreatedAt()).isEqualTo(created);
        assertThat(entity.getUpdatedAt()).isAfterOrEqualTo(created);
    }
}
