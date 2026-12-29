package com.hsp.common.text;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.billing.dto.WaiveLateFeeRequest;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ValidationFailedException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** B-055, B-057: the one rule for every reason. {@code reason.test.ts} reads the same file, so the forms of web and phone answer as the server does. */
class ReasonRulesTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    static Stream<Arguments> cases() throws IOException {
        JsonNode data = JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/test-fixtures/reason-rules.json")));
        return data.get("cases").valueStream().map(c -> {
            String value = c.get("value").asString().repeat(c.has("repeat") ? c.get("repeat").asInt() : 1);
            return Arguments.of(c.get("note").asString(), value, c.get("key").isNull() ? null : c.get("key").asString(), c.has("stored") ? c.get("stored").asString() : value);
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void theServiceAnswersAsTheApps(String note, String value, String key, String stored) {
        if (key == null) {
            assertThat(ReasonRules.require("reason", value)).isEqualTo(stored);
        } else {
            assertThatThrownBy(() -> ReasonRules.require("reason", value)).isInstanceOfSatisfying(ValidationFailedException.class,
                    e -> assertThat(e.violations()).extracting(FieldViolation::field, FieldViolation::messageKey).containsExactly(org.assertj.core.groups.Tuple.tuple("reason", key)));
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void theFormAnswersAsTheApps(String note, String value, String key, String stored) {
        WaiveLateFeeRequest form = new WaiveLateFeeRequest(value);
        assertThat(VALIDATOR.validate(form)).extracting(v -> v.getMessageTemplate()).isEqualTo(key == null ? java.util.List.of() : java.util.List.of("{" + key + "}"));
        if (key == null) {
            assertThat(form.reason()).isEqualTo(stored);
        }
    }

    @Test
    void nothingAtAll() {
        assertThat(ReasonRules.clean(null)).isNull();
        assertThat(VALIDATOR.validate(new WaiveLateFeeRequest(null))).extracting(v -> v.getMessageTemplate()).containsExactly("{validation.required}");
        assertThatThrownBy(() -> ReasonRules.require("reason", null)).isInstanceOf(ValidationFailedException.class);
    }
}
