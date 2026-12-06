package com.datasync.sync.idempotency;

import com.datasync.sync.dto.PushOperationRequest;
import com.datasync.sync.enums.OperationType;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OperationFingerprintServiceTest {
    private final OperationFingerprintService fingerprints = new OperationFingerprintService(new CanonicalJsonSerializer());

    @Test
    void bindsEveryBusinessFieldAndIgnoresInputObjectOrdering() throws Exception {
        var json = new ObjectMapper();
        UUID project = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        UUID operation = UUID.randomUUID();
        UUID collection = UUID.randomUUID();
        UUID document = UUID.randomUUID();
        var data = json.readTree("{\"a\":2,\"b\":null}");
        var request = new PushOperationRequest(operation, collection, document, OperationType.UPDATE, 1L, data);
        String hash = fingerprints.fingerprint(project, device, request);
        assertThat(hash).matches("[a-f0-9]{64}").isEqualTo(fingerprints.fingerprint(project, device,
                new PushOperationRequest(operation, collection, document, OperationType.UPDATE, 1L,
                        json.readTree("{\"b\":null,\"a\":2}"))));
        assertThat(fingerprints.fingerprint(UUID.randomUUID(), device, request)).isNotEqualTo(hash);
        assertThat(fingerprints.fingerprint(project, UUID.randomUUID(), request)).isNotEqualTo(hash);
        for (var modified : java.util.List.of(
                new PushOperationRequest(UUID.randomUUID(), collection, document, OperationType.UPDATE, 1L, data),
                new PushOperationRequest(operation, UUID.randomUUID(), document, OperationType.UPDATE, 1L, data),
                new PushOperationRequest(operation, collection, UUID.randomUUID(), OperationType.UPDATE, 1L, data),
                new PushOperationRequest(operation, collection, document, OperationType.CREATE, 1L, data),
                new PushOperationRequest(operation, collection, document, OperationType.UPDATE, 0L, data),
                new PushOperationRequest(operation, collection, document, OperationType.UPDATE, 1L, json.createObjectNode()))) {
            assertThat(fingerprints.fingerprint(project, device, modified)).isNotEqualTo(hash);
        }
    }
}
