package com.datasync.conflict;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.springframework.stereotype.Service;

@Service
public class ThreeWayMergeService {
    public MergeResult merge(JsonNode base, JsonNode server, JsonNode client) {
        var fields = new ArrayList<String>();
        JsonNode value = mergeAt(base, server, client, "", fields);
        return new MergeResult(value, List.copyOf(fields));
    }

    private JsonNode mergeAt(JsonNode base, JsonNode server, JsonNode client, String path, List<String> conflicts) {
        if (equivalent(base, client) || equivalent(server, client)) {
            return copy(server);
        }
        if (equivalent(base, server)) {
            return copy(client);
        }
        if (server != null && server.isObject() && client != null && client.isObject()
                && (base == null || base.isObject())) {
            var keys = new TreeSet<String>();
            if (base != null) {
                base.fieldNames().forEachRemaining(keys::add);
            }
            server.fieldNames().forEachRemaining(keys::add);
            client.fieldNames().forEachRemaining(keys::add);
            var merged = JsonNodeFactory.instance.objectNode();
            for (String key : keys) {
                var value = mergeAt(base == null ? null : base.get(key), server.get(key), client.get(key),
                        path + "/" + key.replace("~", "~0").replace("/", "~1"), conflicts);
                if (value != null) {
                    merged.set(key, value);
                }
            }
            return merged;
        }
        conflicts.add(path);
        return null;
    }

    private static boolean equivalent(JsonNode left, JsonNode right) {
        if (left == null || right == null) {
            return left == right;
        }
        return left.equals((a, b) -> a.isNumber() && b.isNumber()
                ? a.decimalValue().compareTo(b.decimalValue()) : a.equals(b) ? 0 : 1, right);
    }

    private static JsonNode copy(JsonNode value) {
        return value == null ? null : value.deepCopy();
    }

    public record MergeResult(JsonNode snapshot, List<String> fields) {}
}
