package com.hsp.statement.matching;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.stream.StreamSupport;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The made-up lines with their right answers ({@code match-cases.json}, F-012.1 US-12). Optional since design section 13: a payment says {@code fromLine}
 * ({@code SAME_STATEMENT} or {@code OTHER_STATEMENT}; without it a person typed it) and {@code recordedAt}; a case has {@code twins}, {@code chosen} and {@code chosenAt}.
 */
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

    /** Another line of the bank account. @param receipt of its payment, or null @param reference null for the one of the line */
    record TwinCase(boolean sameStatement, boolean setAside, String receipt, String reference) {}

    /** @param flat the label of a flat that a person chose */
    record ChosenCase(String flat, BigDecimal amount) {}

    static List<TwinCase> twins(JsonNode c) {
        return list(c.path("twins")).stream().map(t -> new TwinCase(sameStatement(t.path("statement")), t.path("setAside").asBoolean(), text(t.path("receipt")), text(t.path("reference")))).toList();
    }

    static List<ChosenCase> chosen(JsonNode c) {
        return list(c.path("chosen")).stream().map(p -> new ChosenCase(p.path("flat").asString(), new BigDecimal(p.path("amount").asString()))).toList();
    }

    static Instant instant(JsonNode n) {
        return text(n) == null ? null : Instant.parse(text(n));
    }

    static boolean sameStatement(JsonNode n) {
        return switch (n.asString()) {
            case "SAME_STATEMENT" -> true;
            case "OTHER_STATEMENT" -> false;
            default -> throw new IllegalArgumentException("a statement is SAME_STATEMENT or OTHER_STATEMENT");
        };
    }

    static String text(JsonNode n) {
        return n.isNull() || n.isMissingNode() ? null : n.asString();
    }

    static List<JsonNode> list(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false).toList();
    }
}
