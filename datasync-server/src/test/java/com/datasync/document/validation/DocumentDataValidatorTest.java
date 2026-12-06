package com.datasync.document.validation;

import com.datasync.document.exception.InvalidDocumentException;
import com.datasync.document.exception.InvalidDocumentException.Reason;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentDataValidatorTest {
    private final ObjectMapper json = new ObjectMapper();
    private final DocumentDataValidator validator = new DocumentDataValidator(json, new DocumentLimits(64, 3));

    @Test
    void acceptsEmptyAndNestedObjectsWithArraysAndNulls() throws Exception {
        validator.validate(json.readTree("{}"));
        validator.validate(json.readTree("{\"a\":[{\"b\":null},true,42,\"text\"]}"));
    }

    @Test
    void rejectsNonObjectsAndNonFiniteNumbers() throws Exception {
        rejected(() -> validator.validate(null), Reason.SHAPE);
        for (String value : new String[] {"null", "1", "[]", "false", "\"text\""}) {
            rejected(() -> validator.validate(json.readTree(value)), Reason.SHAPE);
        }
        rejected(() -> validator.validate(json.createObjectNode().set("number",
                JsonNodeFactory.instance.numberNode(Double.NaN))), Reason.SHAPE);
    }

    @Test
    void measuresUtf8BytesAtTheExactBoundary() {
        var limited = new DocumentDataValidator(json, new DocumentLimits(10, 3));
        limited.validate(json.createObjectNode().put("a", "é"));
        rejected(() -> limited.validate(json.createObjectNode().put("a", "éa")), Reason.SIZE);
    }

    @Test
    void countsOnlyContainerLevelsStartingAtTheRoot() throws Exception {
        validator.validate(json.readTree("{\"a\":[{}]}"));
        rejected(() -> validator.validate(json.readTree("{\"a\":[{\"b\":[]}]}")), Reason.DEPTH);
    }

    private void rejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable operation, Reason reason) {
        assertThatThrownBy(operation).isInstanceOfSatisfying(InvalidDocumentException.class,
                failure -> org.assertj.core.api.Assertions.assertThat(failure.reason()).isEqualTo(reason));
    }
}
