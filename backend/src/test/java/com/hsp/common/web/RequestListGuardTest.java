package com.hsp.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.validation.NoNullElements;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** B-051 (F-008 design 5.1): sizes first, large lists element by element with an end, everything else left to Bean Validation. */
class RequestListGuardTest {

    record Row(@NotNull(message = "{validation.required}") String id, @Max(value = 9, message = "{validation.max}") Integer units) {}

    record Small(@Size(min = 1, max = 3, message = "{validation.fileCount}") @NoNullElements List<@Valid Row> rows, String text) {}

    record Large(@Size(max = 500, message = "{validation.size}") @NoNullElements List<Row> rows) {}

    record Outer(Small small, Large large, @Size(max = 2) Map<String, Row> byName, Set<String> unlimited) {}

    record Nested(@Size(max = 3) List<Large> larges) {}

    static class Base {
        @Size(max = 2) List<String> inherited;
    }

    static class Bean extends Base {
        static final List<String> CONSTANT = Collections.nCopies(1000, "x");
        String name = "bean";
    }

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();
    private final RequestListGuard guard = new RequestListGuard(VALIDATOR);
    private static final Row GOOD = new Row("a", 1);
    private static final Row BAD = new Row(null, 10);

    private List<FieldViolation> refused(Object body) {
        ValidationFailedException e = catchThrowableOfType(ValidationFailedException.class, () -> guard.check(body));
        assertThat(e).as("refused").isNotNull();
        assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThat(e.detailArgs()).containsExactly(e.violations().size());
        return e.violations();
    }

    private void accepted(Object body) {
        assertThatCode(() -> guard.check(body)).doesNotThrowAnyException();
    }

    @Test
    void aListOverItsSizeIsOneErrorAtTheList() {
        assertThat(refused(new Small(Collections.nCopies(4, null), null))).containsExactly(new FieldViolation("rows", "validation.fileCount", Map.of("min", 1, "max", 3)));
        assertThat(refused(new Outer(new Small(Collections.nCopies(40_000, null), null), null, null, null))).extracting(FieldViolation::field).containsExactly("small.rows");
        accepted(new Small(List.of(GOOD, GOOD, GOOD), null));
        accepted(new Small(null, null));
        accepted(new Outer(null, null, null, null));
    }

    @Test
    void aListWithoutASizeIsNeverUnlimited() {
        accepted(new Outer(null, null, null, texts(200)));
        assertThat(refused(new Outer(null, null, null, texts(201)))).containsExactly(FieldViolation.size("unlimited", 0, 200));
    }

    private static Set<String> texts(int n) {
        return IntStream.range(0, n).mapToObj(String::valueOf).collect(java.util.stream.Collectors.toSet());
    }

    @Test
    void mapsInheritedFieldsAndListsInsideElementsAreFound() {
        assertThat(refused(new Outer(null, null, Map.of("a", GOOD, "b", GOOD, "c", GOOD), null))).extracting(FieldViolation::field).containsExactly("byName");
        Bean bean = new Bean();
        accepted(bean);
        bean.inherited = List.of("1", "2", "3");
        assertThat(refused(bean)).extracting(FieldViolation::field).containsExactly("inherited");
        assertThat(refused(new Nested(List.of(new Large(List.of()), new Large(Collections.nCopies(501, GOOD)))))).extracting(FieldViolation::field).containsExactly("larges[1].rows");
        assertThat(refused(new Nested(List.of(new Large(List.of(GOOD, BAD)))))).extracting(FieldViolation::field).containsExactly("larges[0].rows[1].id", "larges[0].rows[1].units");
    }

    /** The size of every list counts before any element of any list is looked at. */
    @Test
    void sizesComeFirst() {
        Outer both = new Outer(new Small(Collections.nCopies(4, GOOD), null), new Large(List.of(BAD)), null, null);
        assertThat(refused(both)).extracting(FieldViolation::field).containsExactly("small.rows");
    }

    /** The errors of a large list look exactly like those of {@code @Valid}: path, key, and the numbers for the text. */
    @Test
    void elementsOfALargeListKeepTheirPathsAndKeys() {
        List<FieldViolation> v = refused(new Large(List.of(GOOD, BAD, GOOD, new Row("b", 11))));
        assertThat(v).extracting(FieldViolation::field).containsExactly("rows[1].id", "rows[1].units", "rows[3].units");
        assertThat(v).extracting(FieldViolation::messageKey).containsExactly("validation.required", "validation.max", "validation.max");
        assertThat(v.get(1).params()).containsEntry("value", 9L);
        accepted(new Large(Collections.nCopies(500, GOOD)));
    }

    @Test
    void aLargeListStopsAfterTwentyBadElements() {
        assertThat(refused(new Large(Collections.nCopies(500, BAD)))).hasSize(40);
        List<Row> late = new ArrayList<>(Collections.nCopies(500, GOOD));
        late.set(499, BAD);
        assertThat(refused(new Large(late))).extracting(FieldViolation::field).containsExactly("rows[499].id", "rows[499].units");
    }

    /** Left to Bean Validation: the elements of a small list, and one single error for empty elements. */
    @Test
    void smallListsAndEmptyElementsAreNotTheBusinessOfTheGuard() {
        accepted(new Small(List.of(BAD), null));
        accepted(new Large(Collections.nCopies(500, null)));
        accepted(null);
        accepted("text");
        accepted(Collections.nCopies(3, null));
        assertThat(VALIDATOR.validate(new Large(Collections.nCopies(500, null)))).hasSize(1).first()
                .satisfies(v -> assertThat(v.getPropertyPath()).hasToString("rows"));
        assertThat(VALIDATOR.validate(new Large(List.of(GOOD)))).isEmpty();
        assertThat(VALIDATOR.validate(new Large(null))).isEmpty();
    }
}
