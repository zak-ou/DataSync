package com.datasync.sync.idempotency;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class CanonicalJsonSerializer {
    private final JsonFactory factory = new JsonFactory();

    public byte[] serialize(JsonNode value) {
        var bytes = new ByteArrayOutputStream();
        try (var writer = factory.createGenerator(bytes)) {
            write(writer, value);
        } catch (IOException ex) {
            throw new UncheckedIOException("Cannot canonicalize Push operation", ex);
        }
        return bytes.toByteArray();
    }

    private void write(JsonGenerator writer, JsonNode value) throws IOException {
        switch (value.getNodeType()) {
            case OBJECT -> {
                writer.writeStartObject();
                for (var field : value.properties().stream().sorted(Map.Entry.comparingByKey()).toList()) {
                    writer.writeFieldName(field.getKey());
                    write(writer, field.getValue());
                }
                writer.writeEndObject();
            }
            case ARRAY -> {
                writer.writeStartArray();
                for (JsonNode child : value) {
                    write(writer, child);
                }
                writer.writeEndArray();
            }
            case NUMBER -> writer.writeNumber(canonicalNumber(value.decimalValue()));
            case STRING -> writer.writeString(value.textValue());
            case BOOLEAN -> writer.writeBoolean(value.booleanValue());
            case NULL -> writer.writeNull();
            default -> throw new IllegalArgumentException("Unsupported JSON node for fingerprinting");
        }
    }

    private String canonicalNumber(BigDecimal value) {
        if (value.signum() == 0) {
            return "0";
        }
        String coefficient = value.unscaledValue().toString();
        int end = coefficient.length();
        while (coefficient.charAt(end - 1) == '0') {
            end--;
        }
        long exponent = (long) coefficient.length() - end - value.scale();
        return exponent == 0 ? coefficient.substring(0, end) : coefficient.substring(0, end) + "e" + exponent;
    }
}
