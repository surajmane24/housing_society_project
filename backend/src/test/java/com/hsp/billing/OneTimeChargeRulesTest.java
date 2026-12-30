package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.dto.OneTimeChargeForm;
import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.ChargeCategory;
import com.hsp.billing.entity.ChargeMethod;
import com.hsp.billing.service.ChargeCommand;
import com.hsp.billing.service.OneTimeChargeRules;
import com.hsp.common.error.FieldViolation;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** F-006 AC-1.3 (design 3.3): every rule of the form, with its field and message key, at the limits and just beyond. */
class OneTimeChargeRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
    private static final UUID FLAT = UUID.randomUUID();

    private static OneTimeChargeForm form(String title, ChargeCategory category, String description, ChargeMethod method, String rate, AppliesTo appliesTo, List<UUID> flats, LocalDate due) {
        return new OneTimeChargeForm(title, category, description, method, rate == null ? null : new BigDecimal(rate), appliesTo, flats, due);
    }

    private static List<String> errors(OneTimeChargeForm f) {
        return OneTimeChargeRules.validate(OneTimeChargeRules.clean(f), TODAY, "").stream().map(v -> v.field() + " " + v.messageKey()).toList();
    }

    private static List<String> title(String v) {
        return errors(form(v, ChargeCategory.FINE, null, ChargeMethod.FIXED_PER_FLAT, "1.00", AppliesTo.ALL_FLATS, null, TODAY));
    }

    private static List<String> description(String v) {
        return errors(form("Lift", ChargeCategory.FINE, v, ChargeMethod.FIXED_PER_FLAT, "1.00", AppliesTo.ALL_FLATS, null, TODAY));
    }

    private static List<String> rate(ChargeMethod method, String v) {
        return errors(form("Lift", ChargeCategory.FINE, null, method, v, AppliesTo.ALL_FLATS, null, TODAY));
    }

    private static List<String> due(LocalDate v) {
        return errors(form("Lift", ChargeCategory.FINE, null, ChargeMethod.FIXED_PER_FLAT, "1.00", AppliesTo.ALL_FLATS, null, v));
    }

    private static List<String> flats(AppliesTo appliesTo, List<UUID> flats) {
        return errors(form("Lift", ChargeCategory.FINE, null, ChargeMethod.FIXED_PER_FLAT, "1.00", appliesTo, flats, TODAY));
    }

    @Test
    void cleanTrimsAndTurnsBlankIntoNull() {
        ChargeCommand c = OneTimeChargeRules.clean(form("  Lift repair \t", ChargeCategory.REPAIRS, "   ", ChargeMethod.FIXED_PER_FLAT, "100", AppliesTo.ALL_FLATS, null, TODAY));
        assertThat(c.title()).isEqualTo("Lift repair");
        assertThat(c.description()).isNull();
        assertThat(c.rate()).isEqualTo(new BigDecimal("100.00"));
        assertThat(c.flatIds()).isEmpty();
    }

    @Test
    void titleIsRequiredAndHas3To60CharactersAfterTrimming() {
        assertThat(title(null)).containsExactly("title validation.required");
        assertThat(title("   ")).containsExactly("title validation.required");
        assertThat(title(" ab ")).containsExactly("title validation.size");
        assertThat(title("abc")).isEmpty();
        assertThat(title("x".repeat(60))).isEmpty();
        assertThat(title("x".repeat(61))).containsExactly("title validation.size");
    }

    @Test
    void descriptionHasAtMost200Characters() {
        assertThat(description("x".repeat(200))).isEmpty();
        assertThat(description("x".repeat(201))).containsExactly("description validation.size");
    }

    /** B-050 (D-32): characters are code points, as {@code char_length} of the database counts them; {@code charges.test.ts} has the same cases. */
    @Test
    void anEmojiIsOneCharacterAndADevanagariSignToo() {
        assertThat(title("\uD83C\uDF89a")).as("two characters, three units").containsExactly("title validation.size");
        assertThat(title("\uD83C\uDF89ab")).isEmpty();
        assertThat(title("\uD83C\uDF89".repeat(60))).isEmpty();
        assertThat(title("\uD83C\uDF89".repeat(61))).containsExactly("title validation.size");
        assertThat(title("कर")).containsExactly("title validation.size");
        assertThat(title("लिफ्ट दुरुस्ती")).isEmpty();
        assertThat(title("होली का त्योहार")).isEmpty();
        assertThat(title("र".repeat(60))).isEmpty();
        assertThat(title("र".repeat(61))).containsExactly("title validation.size");
        assertThat(title("ab\u00a0\u00a0")).as("other spaces at the ends").containsExactly("title validation.size");
        assertThat(title("\u00a0\u3000")).containsExactly("title validation.required");
        assertThat(description("\uD83C\uDF89".repeat(200))).isEmpty();
        assertThat(description("\uD83C\uDF89".repeat(201))).containsExactly("description validation.size");
    }

    @Test
    void theRateHasALimitPerMethodAndTwoDecimals() {
        assertThat(rate(ChargeMethod.FIXED_PER_FLAT, "0.01")).isEmpty();
        assertThat(rate(ChargeMethod.FIXED_PER_FLAT, "9999999.99")).isEmpty();
        assertThat(rate(ChargeMethod.PER_SQFT, "1000.00")).isEmpty();
        assertThat(rate(ChargeMethod.FIXED_PER_FLAT, "10.500")).as("trailing zeros are no extra decimals").isEmpty();
        for (String bad : new String[] {"0.00", "-1.00", "10000000.00"}) {
            assertThat(rate(ChargeMethod.FIXED_PER_FLAT, bad)).as(bad).containsExactly("rate validation.rateRange");
        }
        assertThat(rate(ChargeMethod.PER_SQFT, "1000.01")).containsExactly("rate validation.rateRange");
        assertThat(rate(ChargeMethod.FIXED_PER_FLAT, "10.555")).containsExactly("rate validation.money");
        assertThat(rate(ChargeMethod.FIXED_PER_FLAT, null)).containsExactly("rate validation.required");
        List<FieldViolation> v = OneTimeChargeRules.validate(OneTimeChargeRules.clean(form("Lift", ChargeCategory.FINE, null, ChargeMethod.PER_SQFT, "1000.01", AppliesTo.ALL_FLATS, null, TODAY)), TODAY, "charge.");
        assertThat(v).singleElement().satisfies(x -> {
            assertThat(x.field()).isEqualTo("charge.rate");
            assertThat(x.params()).containsEntry("min", "0.01").containsEntry("max", "1000.00");
        });
    }

    @Test
    void perUnitAndRentedFlatsAreNotPossible() {
        assertThat(rate(ChargeMethod.PER_UNIT, "1.00")).containsExactly("method validation.methodNotAllowed");
        assertThat(flats(AppliesTo.RENTED_FLATS, null)).containsExactly("appliesTo validation.appliesToNotAllowed");
    }

    @Test
    void theDueDateIsTodayTo60DaysLater() {
        assertThat(due(TODAY)).isEmpty();
        assertThat(due(TODAY.plusDays(60))).isEmpty();
        assertThat(due(TODAY.minusDays(1))).containsExactly("dueDate validation.dateRange");
        assertThat(due(TODAY.plusDays(61))).containsExactly("dueDate validation.dateRange");
    }

    @Test
    void selectedFlatsNeedOneTo5000DifferentFlatsAndAllFlatsNone() {
        assertThat(flats(AppliesTo.SELECTED_FLATS, null)).containsExactly("flatIds validation.flatsRequired");
        assertThat(flats(AppliesTo.SELECTED_FLATS, List.of())).containsExactly("flatIds validation.flatsRequired");
        assertThat(flats(AppliesTo.SELECTED_FLATS, List.of(FLAT))).isEmpty();
        assertThat(flats(AppliesTo.SELECTED_FLATS, List.of(FLAT, FLAT))).containsExactly("flatIds validation.duplicate");
        assertThat(flats(AppliesTo.SELECTED_FLATS, Stream.generate(UUID::randomUUID).limit(5000).toList())).isEmpty();
        assertThat(flats(AppliesTo.SELECTED_FLATS, Collections.nCopies(5001, FLAT))).containsExactly("flatIds validation.size");
        assertThat(flats(AppliesTo.ALL_FLATS, List.of(FLAT))).containsExactly("flatIds validation.flatsNotForAll");
    }

    @Test
    void anEmptyFormNamesEveryRequiredFieldAtOnce() {
        assertThat(errors(form(null, null, null, null, null, null, null, null))).containsExactlyInAnyOrder("title validation.required", "category validation.required", "method validation.required",
                "rate validation.required", "appliesTo validation.required", "dueDate validation.required");
    }
}
