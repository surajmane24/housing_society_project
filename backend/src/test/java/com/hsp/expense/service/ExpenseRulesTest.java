package com.hsp.expense.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.time.BusinessTime;
import com.hsp.expense.dto.ExpenseForm;
import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.entity.ExpensePaymentMode;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** F-007 AC-1.4 to AC-1.6 and the reason of AC-4.5, at their limits. */
class ExpenseRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

    private static ExpenseForm form(LocalDate date, String category, String vendor, String amount, String description, String billNumber, String mode, String reference, List<UUID> files) {
        return new ExpenseForm(date, category, vendor, amount == null ? null : new BigDecimal(amount), description, billNumber, mode, reference, files);
    }

    private static List<String> problems(ExpenseForm f, LocalDate today) {
        return ExpenseRules.validate(ExpenseRules.clean(f), today).stream().map(v -> v.field() + ":" + v.messageKey()).toList();
    }

    private static List<String> date(LocalDate date) {
        return problems(form(date, "WATER", "Tanker", "1", null, null, null, null, null), TODAY);
    }

    private static List<String> amount(String amount) {
        return problems(form(TODAY, "WATER", "Tanker", amount, null, null, null, null, null), TODAY);
    }

    private static List<String> vendor(String vendor) {
        return problems(form(TODAY, "WATER", vendor, "1", null, null, null, null, null), TODAY);
    }

    @Test
    void theFormIsTrimmedAndEmptyTextsBecomeNull() {
        UUID file = UUID.randomUUID();
        ExpenseCommand c = ExpenseRules.clean(form(TODAY, "REPAIRS_MAINTENANCE", "  Sharma Electricals ", "12500", " Pump motor, B wing ", "   ", "CHEQUE", " 004512 ", List.of(file)));
        assertThat(c).isEqualTo(new ExpenseCommand(TODAY, ExpenseCategory.REPAIRS_MAINTENANCE, "Sharma Electricals", new BigDecimal("12500.00"), "Pump motor, B wing", null,
                ExpensePaymentMode.CHEQUE, "004512", List.of(file), List.of()));
        assertThat(ExpenseRules.validate(c, TODAY)).isEmpty();
    }

    /** AC-1.4: all errors at once, each at its field. */
    @Test
    void everyErrorAtOnce() {
        UUID file = UUID.randomUUID();
        assertThat(problems(form(null, null, null, null, null, null, null, null, null), TODAY)).containsExactlyInAnyOrder("expenseDate:validation.required",
                "category:validation.required", "vendor:validation.required", "amount:validation.required");
        assertThat(problems(form(TODAY.plusDays(1), "FOOD", "x", "0", "d".repeat(201), "b".repeat(31), "CARD", "r".repeat(36), List.of(file, file)), TODAY))
                .containsExactlyInAnyOrder("expenseDate:validation.dateRange", "category:validation.invalid", "vendor:validation.size", "amount:validation.amountRange",
                        "description:validation.size", "billNumber:validation.size", "paymentMode:validation.invalid", "paymentReference:validation.size", "fileIds:validation.duplicate");
        String hidden = "a\u202Eb";
        assertThat(problems(form(TODAY, "WATER", hidden, "1", hidden, hidden, null, hidden, Arrays.asList(file, null)), TODAY)).containsExactlyInAnyOrder("vendor:validation.text",
                "description:validation.text", "billNumber:validation.text", "paymentReference:validation.text", "fileIds:validation.invalid");
    }

    @ParameterizedTest
    @ValueSource(strings = {"category", "CATEGORY ", "water", "0", "WATER,LIFT"})
    void onlyTheExactChoicesAreKnown(String category) {
        assertThat(problems(form(TODAY, category, "Tanker", "1", null, null, null, null, null), TODAY)).containsExactly("category:validation.invalid");
    }

    /** AC-1.5. An exponent never gets here: it is refused while the request is read ({@code ExpenseCreateIT.exponentRefused}). */
    @Test
    void amounts() {
        for (String good : new String[] {"0.01", "1", "0.1", "12500.00", "99999999.99"}) {
            assertThat(amount(good)).as(good).isEmpty();
        }
        for (String bad : new String[] {"0", "0.00", "-1", "-0.01", "0.001", "1.234", "1.230", "0.009", "100000000", "99999999.991", "9".repeat(400)}) {
            assertThat(amount(bad)).as(bad).containsExactly("amount:validation.amountRange");
        }
        assertThat(ExpenseRules.clean(form(TODAY, "WATER", "Tanker", "0.1", null, null, null, null, null)).amount().toPlainString()).isEqualTo("0.10");
    }

    /** AC-1.6. */
    @Test
    void dates() {
        assertThat(date(TODAY)).isEmpty();
        assertThat(date(TODAY.minusDays(365))).isEmpty();
        assertThat(date(TODAY.plusDays(1))).containsExactly("expenseDate:validation.dateRange");
        assertThat(date(TODAY.minusDays(366))).containsExactly("expenseDate:validation.dateRange");
        FieldViolation v = ExpenseRules.validate(ExpenseRules.clean(form(TODAY.plusDays(1), "WATER", "Tanker", "1", null, null, null, null, null)), TODAY).getFirst();
        assertThat(v.params()).containsEntry("min", "2025-12-23").containsEntry("max", "2026-12-23");
    }

    /** AC-1.6: at 00:30 in India on 01-Jan-2027 it is still 2026 in UTC. */
    @Test
    void todayIsTheDayInIndia() {
        Clock newYear = Clock.fixed(Instant.parse("2026-12-31T19:00:00Z"), ZoneOffset.UTC);
        LocalDate today = BusinessTime.today(newYear);
        assertThat(problems(form(LocalDate.of(2027, 1, 1), "WATER", "Tanker", "1", null, null, null, null, null), today)).isEmpty();
        assertThat(problems(form(LocalDate.of(2027, 1, 2), "WATER", "Tanker", "1", null, null, null, null, null), today)).containsExactly("expenseDate:validation.dateRange");
    }

    @Test
    void theVendorHasTwoToHundredCharactersAndStartsWithALetterOrDigit() {
        for (String good : new String[] {"AB", " AB ", "3M", "a".repeat(100), " " + "a".repeat(100) + " ", "Watchman salary: R. Pawar", "शर्मा इलेक्ट्रिकल्स", "A <script>alert(1)</script>"}) {
            assertThat(vendor(good)).as(good).isEmpty();
        }
        assertThat(vendor(" A ")).containsExactly("vendor:validation.size");
        assertThat(vendor("a".repeat(101))).containsExactly("vendor:validation.size");
        assertThat(vendor("   ")).containsExactly("vendor:validation.required");
        for (String bad : new String[] {"=1+1", "@home", "-5", "<b>x</b>", "Tanker\n", "\tTanker", "a\u0000b", "a\u200Bb", "\uD800ab"}) {
            assertThat(vendor(bad)).as(bad).containsExactly("vendor:validation.text");
        }
    }

    /** B-050: characters, not UTF-16 units; the database counts the same way. */
    @Test
    void anEmojiIsOneCharacter() {
        assertThat(vendor("A" + "😀".repeat(99))).isEmpty();
        assertThat(vendor("A" + "😀".repeat(100))).containsExactly("vendor:validation.size");
        assertThat(problems(form(TODAY, "WATER", "Tanker", "1", "😀".repeat(200), null, null, null, null), TODAY)).isEmpty();
    }

    /** AC-1.9: such a text is only a text. */
    @Test
    void descriptionAndBillNumberTakeAnyVisibleText() {
        assertThat(problems(form(TODAY, "WATER", "Tanker", "1", "<script>alert(1)</script>", "=1+1", null, "%_\\", null), TODAY)).isEmpty();
    }

    /** AC-4.5: counted after trimming (B-055). */
    @ParameterizedTest
    @CsvSource(textBlock = """
            '',            validation.required
            '     ',       validation.required
            'four',        validation.size
            '  four   ',   validation.size
            '😀😀😀',      validation.size
            """)
    void aShortReasonIsRefused(String reason, String key) {
        reasonRefused(reason, key);
    }

    private static void reasonRefused(String reason, String key) {
        assertThatThrownBy(() -> ExpenseRules.requireReason(reason)).isInstanceOfSatisfying(ValidationFailedException.class,
                e -> assertThat(((HspException) e).violations()).extracting(FieldViolation::field, FieldViolation::messageKey).containsExactly(org.assertj.core.groups.Tuple.tuple("reason", key)));
    }

    @Test
    void aReasonHasFiveTo200Characters() {
        assertThat(ExpenseRules.requireReason("  typed twice ")).isEqualTo("typed twice");
        assertThat(ExpenseRules.requireReason("r".repeat(200))).hasSize(200);
        reasonRefused(null, "validation.required");
        reasonRefused("r".repeat(201), "validation.size");
        reasonRefused("typed\ntwice", "validation.text");
    }

    /** The web form refuses exactly what the server refuses: {@code expenses.test.ts} reads the same file. */
    @Test
    void theFormOfTheWebHasTheSameRules() throws Exception {
        JsonNode data = JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/test-fixtures/expense-rules.json")));
        LocalDate today = LocalDate.parse(data.get("today").asString());
        for (JsonNode c : data.get("cases").values()) {
            String field = c.get("field").asString();
            String value = c.get("value").asString();
            ExpenseForm f = form("expenseDate".equals(field) ? LocalDate.parse(value) : today, "category".equals(field) ? value : "WATER", "vendor".equals(field) ? value : "Tanker",
                    "amount".equals(field) ? value : "1", "description".equals(field) ? value : null, "billNumber".equals(field) ? value : null,
                    "paymentMode".equals(field) ? value : null, "paymentReference".equals(field) ? value : null, null);
            assertThat(problems(f, today)).as(field + ": " + c.get("note").asString()).isEqualTo(c.get("key").isNull() ? List.of() : List.of(field + ":" + c.get("key").asString()));
        }
        for (JsonNode r : data.get("reasons").values()) {
            if (r.get("key").isNull()) {
                assertThat(ExpenseRules.requireReason(r.get("value").asString())).isNotBlank();
            } else {
                reasonRefused(r.get("value").asString(), r.get("key").asString());
            }
        }
    }

    /** Design 7.3: whatever is logged by accident says nothing about the expense. */
    @Test
    void theFormPrintsNoContent() {
        ExpenseForm f = form(TODAY, "WATER", "SecretVendor", "7654321.09", "SecretText", null, null, null, null);
        assertThat(f + " " + ExpenseRules.clean(f)).isEqualTo("ExpenseForm ExpenseCommand");
    }
}
