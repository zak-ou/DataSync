package com.datasync.sync.controller;

import com.datasync.sync.config.SyncProperties;
import com.datasync.sync.dto.PushRequest;
import com.datasync.sync.validation.PushOperationValidator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.ArrayList;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
@EnableConfigurationProperties(SyncProperties.class)
class PushRequestReader {
    private final SyncProperties limits;
    private final ObjectReader reader;

    PushRequestReader(SyncProperties limits, ObjectMapper json) {
        this.limits = limits;
        var mapper = json.copy().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
        mapper.getFactory().setStreamReadConstraints(StreamReadConstraints.builder()
                .maxNestingDepth(160).maxNumberLength(1000).maxStringLength(limits.maxRequestBytes()).build());
        reader = mapper.readerFor(JsonNode.class).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }

    PushRequest read(HttpServletRequest request) {
        return readWithSize(request).request();
    }

    ParsedPush readWithSize(HttpServletRequest request) {
        int maximum = limits.maxRequestBytes();
        if (request.getContentLengthLong() > maximum) {
            throw tooLarge();
        }
        JsonNode root;
        byte[] body;
        try {
            body = request.getInputStream().readNBytes(maximum + 1);
            if (body.length > maximum) {
                throw tooLarge();
            }
            root = reader.readValue(body);
        } catch (IOException ex) {
            throw badEnvelope();
        }
        if (root == null || !root.isObject() || root.size() != 2) {
            throw badEnvelope();
        }
        UUID device = PushOperationValidator.readUuid(root.path("deviceId"));
        JsonNode operations = root.path("operations");
        if (device == null || !operations.isArray() || operations.isEmpty()
                || operations.size() > limits.maxBatchSize()) {
            throw badEnvelope();
        }
        var entries = new ArrayList<JsonNode>(operations.size());
        operations.forEach(entries::add);
        return new ParsedPush(new PushRequest(device, entries), body.length);
    }

    record ParsedPush(PushRequest request, long bytes) {}

    private ResponseStatusException tooLarge() {
        return new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Push body exceeds the configured limit");
    }

    private ResponseStatusException badEnvelope() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Push envelope");
    }
}
