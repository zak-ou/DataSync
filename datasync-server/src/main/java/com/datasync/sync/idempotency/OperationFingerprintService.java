package com.datasync.sync.idempotency;

import com.datasync.sync.dto.PushOperationRequest;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OperationFingerprintService {
    public static final int VERSION = 1;
    private final CanonicalJsonSerializer canonical;

    public String fingerprint(UUID projectId, UUID deviceId, PushOperationRequest operation) {
        var input = JsonNodeFactory.instance.objectNode()
                .put("fingerprintVersion", VERSION)
                .put("projectId", projectId.toString())
                .put("deviceId", deviceId.toString())
                .put("operationId", operation.operationId().toString())
                .put("collectionId", operation.collectionId().toString())
                .put("documentId", operation.documentId().toString())
                .put("type", operation.type().name())
                .put("baseVersion", operation.baseVersion());
        input.set("data", operation.data());
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.serialize(input)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
