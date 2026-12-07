package com.datasync.conflict;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ThreeWayMergeServiceTest {
    private final ObjectMapper json = new ObjectMapper();
    private final ThreeWayMergeService merge = new ThreeWayMergeService();

    @Test
    void mergesNestedChangesWithoutEquatingAbsentAndNull() throws Exception {
        var base = json.readTree("""
                {"profile":{"name":"A","active":true},"remove":null}
                """);
        var server = json.readTree("""
                {"profile":{"name":"B","active":true}}
                """);
        var client = json.readTree("""
                {"profile":{"name":"A","active":false},"remove":null,"marker":null}
                """);
        var result = merge.merge(base, server, client);
        assertThat(result.fields()).isEmpty();
        assertThat(result.snapshot()).isEqualTo(json.readTree("""
                {"profile":{"name":"B","active":false},"marker":null}
                """));
    }

    @Test
    void treatsArraysAndTypeChangesAsAtomicAndEscapesPointers() throws Exception {
        var base = json.readTree("""
                {"a/b~":[1,2],"type":{"name":"A"},"gone":1}
                """);
        var server = json.readTree("""
                {"a/b~":[2,2],"type":true}
                """);
        var client = json.readTree("""
                {"a/b~":[1,3],"type":{"name":"B"},"gone":null}
                """);
        assertThat(merge.merge(base, server, client).fields()).containsExactly("/a~1b~0","/gone","/type");
    }
}
