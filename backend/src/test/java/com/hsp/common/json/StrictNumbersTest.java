package com.hsp.common.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.json.JsonMapper;

/** B-046 (AC-B046.3): what counts as a whole number in a request body, for every whole-number type. */
class StrictNumbersTest {

    private static final List<String> FIELDS = List.of("i", "boxedI", "l", "boxedL", "s", "boxedS", "big");

    record Numbers(int i, Integer boxedI, long l, Long boxedL, short s, Short boxedS, BigInteger big, List<Integer> list) {}

    private final JsonMapper plain = JsonMapper.builder().build();
    private final JsonMapper json = JsonMapper.builder().addModule(new StrictNumbersModule()).build();

    private static String all(String value, String field) {
        StringBuilder sb = new StringBuilder("{\"list\":[1]");
        FIELDS.forEach(f -> sb.append(",\"").append(f).append("\":").append(field == null || field.equals(f) ? value : "1"));
        return sb.append('}').toString();
    }

    @ParameterizedTest
    @ValueSource(strings = {"3", "\"3\"", "-3", "\"-3\"", "0", "\"003\""})
    void aWholeNumberIsReadAsBefore(String value) {
        assertThat(json.readValue(all(value, null), Numbers.class)).isEqualTo(plain.readValue(all(value, null), Numbers.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"3\\u0000\"", "\"\\u00003\"", "1e1", "1E1", "\"1e1\"", "3.5", "3.0", "\"3.5\"", "\" 3\"", "\"3 \"", "\"+3\"", "\"\"", "\"three\"", "\"\\u0663\"", "\"0x10\"", "\"--3\"",
            "99999999999999999999999999999999999999999999999999"})
    void everythingElseIsRefusedOnItsField(String value) {
        for (String field : FIELDS) {
            assertThatThrownBy(() -> json.readValue(all(value, field), Numbers.class)).as(field + " " + value).isInstanceOfSatisfying(InvalidFormatException.class, e -> {
                assertThat(e.getPath()).singleElement().satisfies(r -> assertThat(r.getPropertyName()).isEqualTo(field));
                assertThat(StrictNumbersModule.TYPES).contains(e.getTargetType());
            });
        }
    }

    @Test
    void aNumberOutsideTheTypeIsRefusedAndTheLimitsAreNot() {
        assertThat(json.readValue("[2147483647, \"-2147483648\"]", Integer[].class)).containsExactly(Integer.MAX_VALUE, Integer.MIN_VALUE);
        assertThat(json.readValue("[9223372036854775807]", Long[].class)).containsExactly(Long.MAX_VALUE);
        assertThatThrownBy(() -> json.readValue("[2147483648]", Integer[].class)).isInstanceOf(InvalidFormatException.class);
        assertThatThrownBy(() -> json.readValue("[\"9223372036854775808\"]", Long[].class)).isInstanceOf(InvalidFormatException.class);
        assertThatThrownBy(() -> json.readValue("[32768]", Short[].class)).isInstanceOf(InvalidFormatException.class);
    }

    @Test
    void nullAndMissingValuesStayAsTheyWere() {
        record Boxed(Integer a, Long b, BigInteger c) {}
        assertThat(json.readValue("{\"a\":null}", Boxed.class)).isEqualTo(new Boxed(null, null, null));
        record Primitive(int a) {}
        for (String body : List.of("{}", "{\"a\":null}")) {
            assertThat(outcome(json, body, Primitive.class)).isEqualTo(outcome(plain, body, Primitive.class));
        }
    }

    @Test
    void listsAreCheckedAndDecimalsAndTreesAreNot() {
        assertThatThrownBy(() -> json.readValue("{\"list\":[1,2.5]}", Numbers.class)).isInstanceOf(tools.jackson.core.JacksonException.class);
        assertThat(json.readValue("1.5", Double.class)).isEqualTo(1.5);
        assertThat(json.readValue("{\"a\":1.5}", JsonNode.class).path("a").doubleValue()).isEqualTo(1.5);
    }

    private static Object outcome(JsonMapper mapper, String body, Class<?> type) {
        try {
            return mapper.readValue(body, type);
        } catch (RuntimeException e) {
            return e.getClass();
        }
    }
}
