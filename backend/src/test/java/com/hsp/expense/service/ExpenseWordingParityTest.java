package com.hsp.expense.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.expense.entity.ExpenseCategory;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** F-007 AC-8.6: a message names a category with the same words as the screens (packages/shared/i18n/locales); a change of one alone fails here. */
class ExpenseWordingParityTest {

    @ParameterizedTest
    @ValueSource(strings = {"en", "hi", "mr"})
    void theCategoriesOfTheMessagesAreThoseOfTheScreens(String language) throws Exception {
        JsonNode words = JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/i18n/locales/" + language + ".json"))).get("expenses").get("category");
        Properties bundle = new Properties();
        String file = "en".equals(language) ? "/notifications.properties" : "/notifications_" + language + ".properties";
        try (Reader in = new InputStreamReader(ExpenseWordingParityTest.class.getResourceAsStream(file), StandardCharsets.UTF_8)) {
            bundle.load(in);
        }
        for (ExpenseCategory c : ExpenseCategory.values()) {
            assertThat(bundle.getProperty("notification.expenseCategory." + c)).as(language + " " + c).isNotBlank().isEqualTo(words.get(c.name()).asString());
        }
    }
}
