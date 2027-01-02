package com.hsp.statement.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.entity.PaymentMode;
import com.hsp.billing.service.ReferenceKey;
import com.hsp.common.spreadsheet.Grid;
import com.hsp.common.spreadsheet.GridLimits;
import com.hsp.statement.entity.LineState;
import com.hsp.statement.matching.MatchFacts.FlatFacts;
import com.hsp.statement.matching.MatchFacts.KnownPayment;
import com.hsp.statement.matching.MatchFacts.Remembered;
import com.hsp.statement.matching.MatchFacts.Twin;
import com.hsp.statement.matching.MatchLine.Part;
import com.hsp.statement.matching.MatchResult.Suggestion;
import com.hsp.statement.matching.MatchResult.Why;
import com.hsp.statement.matching.MatchSet.TwinCase;
import com.hsp.statement.reading.ReadRow;
import com.hsp.statement.reading.StatementFiles;
import com.hsp.statement.reading.StatementLayouts;
import com.hsp.statement.reading.StatementRows;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

/**
 * F-012.1 AC-12.1, AC-12.2: the rule against the right answers that were written before it. Every line is made up (Q12): real statements may hold forms that nobody thought of.
 */
class LineMatcherSetTest {

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    private static final UUID STATEMENT = id("this statement");

    private static String text(JsonNode n) {
        return MatchSet.text(n);
    }

    private static UUID statement(boolean same) {
        return same ? STATEMENT : id("another statement");
    }

    /** @param raw the same facts, to add the twins of one case */
    record Society(MatchFacts facts, Map<UUID, String> names, Function<Map<String, List<Twin>>, MatchFacts> raw) {

        Society with(JsonNode c) {
            List<TwinCase> cases = MatchSet.twins(c);
            if (cases.isEmpty()) {
                return this;
            }
            Map<String, List<Twin>> twins = new HashMap<>(); // as the loader gives them
            for (int i = 0; i < cases.size(); i++) {
                TwinCase t = cases.get(i);
                twins.computeIfAbsent(ReferenceKey.key(t.reference() == null ? line(c).reference() : t.reference()), k -> new ArrayList<>()).add(new Twin(id(t.receipt() == null ? "twin " + i : "line of " + t.receipt()), statement(t.sameStatement()), LocalDate.parse(c.path("date").asString()), 2 + i,
                        t.receipt() == null ? null : id(t.receipt()), t.setAside()));
            }
            return new Society(raw.apply(twins), names, raw);
        }
    }

    /** @param shuffle the order of flats and payments; the answer must not depend on it */
    static Society society(JsonNode s, LocalDate today, long shuffle) {
        Map<UUID, String> names = new HashMap<>();
        List<FlatFacts> flats = new ArrayList<>();
        for (JsonNode f : s.path("flats")) {
            String label = f.path("wing").asString() + "-" + f.path("number").asString();
            names.put(id(label), label);
            String changed = text(f.path("occupancyChanged"));
            flats.add(new FlatFacts(id(label), f.path("wing").asString(), f.path("number").asString(), new BigDecimal(f.path("dues").asString()),
                    MatchSet.list(f.path("names")).stream().map(JsonNode::asString).toList(), changed == null ? null : LocalDate.parse(changed)));
        }
        Map<String, UUID> bills = new HashMap<>();
        s.path("liveBills").properties().forEach(e -> bills.put(e.getKey(), id(e.getValue().asString())));
        List<KnownPayment> payments = new ArrayList<>();
        for (JsonNode p : s.path("payments")) {
            String receipt = p.path("receipt").asString();
            names.put(id(receipt), receipt);
            payments.add(new KnownPayment(id(receipt), id(p.path("flat").asString()), receipt, new BigDecimal(p.path("amount").asString()), LocalDate.parse(p.path("receivedOn").asString()),
                    PaymentMode.valueOf(p.path("mode").asString()), text(p.path("reference")), text(p.path("chequeNumber")), MatchSet.instant(p.path("recordedAt")),
                    p.has("fromLine") ? id("line of " + receipt) : null, p.has("fromLine") ? statement(MatchSet.sameStatement(p.path("fromLine"))) : null));
        }
        Map<String, List<Remembered>> upi = new HashMap<>();
        Map<String, List<Remembered>> payer = new HashMap<>();
        for (JsonNode r : s.path("rememberedPayers")) {
            List<Remembered> of = new ArrayList<>();
            r.path("flats").properties().forEach(e -> of.add(new Remembered(id(e.getKey()), LocalDate.parse(e.getValue().asString()))));
            if (r.path("kind").asString().equals("UPI_ID")) {
                upi.put(r.path("payer").asString(), of);
            } else {
                payer.put(MatchFacts.nameKey(r.path("payer").asString()), of);
            }
        }
        Collections.shuffle(flats, new Random(shuffle));
        Collections.shuffle(payments, new Random(shuffle));
        Function<Map<String, List<Twin>>, MatchFacts> facts = twins -> new MatchFacts(today, flats, bills, payments, upi, payer, twins);
        return new Society(facts.apply(Map.of()), names, facts);
    }

    static MatchLine line(JsonNode c) {
        return new MatchLine(id("case"), STATEMENT, LocalDate.parse(c.path("date").asString()), new BigDecimal(c.path("amount").asString()),
                LineTexts.of(c.path("text").asString(), text(c.path("referenceColumn"))), null, MatchSet.chosen(c).stream().map(p -> new Part(id(p.flat()), p.amount())).toList(),
                MatchSet.instant(c.path("chosenAt")));
    }

    /** In the words of the set, so that a difference can be read. */
    private static String say(MatchResult r, Society s) {
        List<String> signs = new ArrayList<>();
        if (r.flatId() != null) {
            signs.add(s.names().get(r.flatId()) + r.reasons());
        }
        for (Suggestion x : r.suggestions()) {
            signs.add(s.names().get(x.flatId()) + x.reasons());
        }
        return r.state() + " " + (r.flatId() == null ? "-" : s.names().get(r.flatId())) + " " + signs + " " + (r.known() == null ? "-" : r.known().why() + " " + s.names().get(r.known().paymentId()));
    }

    private static String expected(JsonNode e) {
        List<String> signs = MatchSet.list(e.path("signs")).stream().map(x -> x.path("flat").asString() + MatchSet.list(x.path("signs")).stream().map(JsonNode::asString).toList()).toList();
        return e.path("state").asString() + " " + (text(e.path("flat")) == null ? "-" : text(e.path("flat"))) + " " + signs + " "
                + (e.path("known").isObject() ? e.path("known").path("why").asString() + " " + text(e.path("known").path("receipt")) : "-");
    }

    @Test
    void everyLineGetsTheAnswerThatWasWrittenFirst() {
        LocalDate today = LocalDate.parse(MatchSet.ROOT.path("today").asString());
        int sure = 0;
        int matched = 0;
        List<String> wrongFlat = new ArrayList<>();
        SoftAssertions all = new SoftAssertions();
        Map<String, Society> societies = new HashMap<>();
        for (JsonNode c : MatchSet.cases()) {
            Society s = societies.computeIfAbsent(c.path("society").asString(), k -> society(MatchSet.ROOT.path("societies").path(k), today, 1));
            MatchLine line = line(c);
            MatchResult r = LineMatcher.match(line, s.with(c).facts());
            JsonNode e = c.path("expected");
            String right = text(e.path("flat"));
            if (r.state() == LineState.MATCHED && !Objects.equals(s.names().get(r.flatId()), right)) {
                wrongFlat.add(c.path("id").asInt() + " " + c.path("text").asString());
            }
            boolean twinIsNamed = r.known() != null && r.known().lineId() != null;
            all.assertThat(twinIsNamed).as(c.path("id").asInt() + " the other line is named").isEqualTo(r.known() != null && r.known().why() == Why.REFERENCE_ON_OTHER_LINE && !MatchSet.twins(c).isEmpty());
            if (right != null && line.chosen().isEmpty()) { // a choice of a person is no sure sign
                sure++;
                matched += r.state() == LineState.MATCHED ? 1 : 0;
            }
            all.assertThat(say(r, s)).as(c.path("id").asInt() + " [" + c.path("text").asString() + "]").isEqualTo(expected(e));
            all.assertThat(line.texts().kind()).as(c.path("id").asInt() + " kind").hasToString(e.path("kind").asString());
            all.assertThat(line.texts().reference()).as(c.path("id").asInt() + " reference").isEqualTo(text(e.path("reference")));
        }
        System.out.println("F-012.1 test set: " + MatchSet.cases().size() + " made-up lines, " + sure + " with a sure sign for one flat, " + matched + " of them Matched, " + wrongFlat.size() + " Matched to a wrong flat");
        assertThat(wrongFlat).as("AC-12.1: Matched to another flat").isEmpty();
        assertThat(matched * 100).as("AC-12.2").isGreaterThanOrEqualTo(sure * 95);
        all.assertAll();
    }

    @Test
    void theOrderOfFlatsAndPaymentsChangesNothing() {
        LocalDate today = LocalDate.parse(MatchSet.ROOT.path("today").asString());
        for (JsonNode c : MatchSet.cases()) {
            JsonNode s = MatchSet.ROOT.path("societies").path(c.path("society").asString());
            MatchResult first = LineMatcher.match(line(c), society(s, today, 1).with(c).facts());
            for (long order = 2; order < 6; order++) {
                assertThat(LineMatcher.match(line(c), society(s, today, order).with(c).facts())).isEqualTo(first);
            }
        }
    }

    /** The whole way from the made-up file to the answer of {@code expected.json}; AC-5.2 to AC-5.6, AC-7.1. */
    @ParameterizedTest
    @ValueSource(strings = {"made-up-statement.xlsx", "made-up-statement.csv"})
    void theSampleGivesWhatItsExplanationSays(String file) throws IOException {
        JsonNode expected = MatchSet.read("expected.json");
        List<FlatFacts> flats = new ArrayList<>();
        Map<UUID, String> names = new HashMap<>();
        Map<String, String> owners = new HashMap<>();
        for (JsonNode f : expected.path("society").path("flats")) {
            String label = f.path("label").asString();
            names.put(id(label), label);
            owners.put(label, f.path("owner").asString());
            flats.add(new FlatFacts(id(label), label.substring(0, 1), label.substring(2), new BigDecimal(f.path("dues").asString()), List.of(f.path("owner").asString()), null));
        }
        Map<String, UUID> bills = new HashMap<>();
        expected.path("society").path("liveBills").properties().forEach(e -> bills.put(e.getKey(), id(e.getValue().asString())));
        Society s = new Society(new MatchFacts(LocalDate.parse(expected.path("today").asString()), flats, bills, List.of(), Map.of(), Map.of(), Map.of()), names, null);
        Grid grid = StatementFiles.read(Files.readAllBytes(Path.of("../packages/shared/test-fixtures/bank-statement").resolve(file)), new GridLimits(1 << 20, 5040, 40, 2000, 1 << 21, 1 << 22)).grid();
        List<ReadRow> rows = StatementRows.read(grid.rows(), StatementLayouts.find(grid.rows(), null).layout(), 5000, null).moneyIn();
        BigDecimal atOnce = BigDecimal.ZERO;
        for (int i = 0; i < rows.size(); i++) {
            ReadRow row = rows.get(i);
            JsonNode e = expected.path("lines").get(i);
            LineTexts texts = LineTexts.of(row.text(), row.reference());
            MatchResult r = LineMatcher.match(new MatchLine(null, null, row.date(), row.moneyIn(), texts, null, List.of(), null), s.facts());
            assertThat(say(r, s)).as("line " + (i + 1)).isEqualTo(expected(e));
            assertThat(texts.reference()).isEqualTo(text(e.path("reference")));
            assertThat(texts.kind()).hasToString(e.path("kind").asString());
            boolean ticked = LineReadiness.isTicked(r.state(), texts.kind(), texts.reference(), r.flatId() == null ? null : owners.get(names.get(r.flatId())), row.moneyIn(), false);
            assertThat(ticked).as("line " + (i + 1)).isEqualTo(e.path("ticked").asBoolean());
            atOnce = ticked ? atOnce.add(row.moneyIn()) : atOnce;
        }
        assertThat(rows).hasSize(expected.path("lines").size());
        assertThat(atOnce).isEqualTo(expected.path("atOnce").path("total").asString());
    }
}
