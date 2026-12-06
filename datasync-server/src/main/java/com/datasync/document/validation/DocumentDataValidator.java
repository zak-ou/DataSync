package com.datasync.document.validation;

import com.datasync.document.exception.InvalidDocumentException;
import com.datasync.document.exception.InvalidDocumentException.Reason;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.NumericNode;
import java.io.IOException;
import java.io.OutputStream;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@EnableConfigurationProperties(DocumentLimits.class)
public class DocumentDataValidator {
    private final ObjectMapper json;
    private final DocumentLimits limits;

    public DocumentDataValidator(ObjectMapper json, DocumentLimits limits) {
        this.json = json;
        this.limits = limits;
    }

    public void validate(JsonNode data) {
        if (data == null || !data.isObject()) {
            throw new InvalidDocumentException(Reason.SHAPE, "Document data must be a JSON object");
        }
        checkStructure(data, 1);
        try {
            json.writer().without(SerializationFeature.INDENT_OUTPUT)
                    .writeValue(new SizeLimit(limits.maxBytes()), data);
        } catch (IOException ex) {
            for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
                if (cause instanceof SizeExceeded) {
                    throw new InvalidDocumentException(Reason.SIZE, "Document exceeds the maximum UTF-8 size");
                }
            }
            throw new InvalidDocumentException(Reason.SHAPE, "Document is not serializable as JSON");
        }
    }

    private void checkStructure(JsonNode node, int depth) {
        if (node.isContainerNode()) {
            if (depth > limits.maxDepth()) {
                throw new InvalidDocumentException(Reason.DEPTH, "Document exceeds the maximum JSON depth");
            }
            node.forEach(child -> checkStructure(child, depth + 1));
        } else if (!(node.isNull() || node.isBoolean() || node.isTextual()
                || (node instanceof NumericNode number && !number.isNaN()))) {
            throw new InvalidDocumentException(Reason.SHAPE, "Document contains an unsupported JSON value");
        }
    }

    private static final class SizeExceeded extends IOException {}

    private static final class SizeLimit extends OutputStream {
        private int remaining;

        private SizeLimit(int limit) {
            remaining = limit;
        }

        @Override
        public void write(int value) throws IOException {
            consume(1);
        }

        @Override
        public void write(byte[] buffer, int offset, int length) throws IOException {
            consume(length);
        }

        private void consume(int length) throws IOException {
            if (length > remaining) {
                throw new SizeExceeded();
            }
            remaining -= length;
        }
    }
}
