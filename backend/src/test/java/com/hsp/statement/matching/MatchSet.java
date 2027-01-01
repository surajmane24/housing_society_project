package com.hsp.statement.matching;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.StreamSupport;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The made-up lines with their right answers ({@code match-cases.json}, F-012.1 US-12). */
final class MatchSet {

    static final JsonNode ROOT = read("match-cases.json");

    private MatchSet() {}

    static JsonNode read(String name) {
        try {
            return JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/test-fixtures/bank-statement").resolve(name)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<JsonNode> cases() {
        return list(ROOT.path("cases"));
    }

    static List<JsonNode> list(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false).toList();
    }
}
