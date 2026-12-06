package com.datasync.sync.idempotency;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.DecimalNode;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CanonicalJsonSerializerTest {
    private final JsonMapper json = JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
    private final CanonicalJsonSerializer serializer = new CanonicalJsonSerializer();

    @Test
    void sortsNestedObjectKeysAndPreservesOrderedValues() throws Exception {
        assertThat(canonical("""
                {"z":null,"b":[true,{"z":1.00,"a":-0.00},false],"a":"É"}
                """)).isEqualTo(canonical("""
                {"b":[true,{"a":0,"z":1},false],"a":"É","z":null}
                """));
        assertThat(canonical("[1,2]")).isNotEqualTo(canonical("[2,1]"));
        assertThat(canonical("{\"x\":null}")).isNotEqualTo(canonical("{}"));
        assertThat(canonical("\" a \"")).isNotEqualTo(canonical("\"a\""));
    }

    @Test
    void comparesNumbersWithoutRoundingOrExpandingExponents() throws Exception {
        assertThat(canonical("1.2345678901234567890123456789000"))
                .isEqualTo(canonical("12345678901234567890123456789e-28"))
                .isNotEqualTo(canonical("1.23456789012345678901234567891"));
        var extreme = new DecimalNode(new BigDecimal(BigInteger.valueOf(100), -Integer.MAX_VALUE));
        assertThat(new String(serializer.serialize(extreme), StandardCharsets.UTF_8)).isEqualTo("1e2147483649");
    }

    private String canonical(String input) throws Exception {
        return new String(serializer.serialize(json.readTree(input)), StandardCharsets.UTF_8);
    }
}
