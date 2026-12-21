package com.hsp.billing.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * F-010 D-4 (guard a): the four dues reminder lines in {@code notifications*.properties} have the same keys and texts as F-005
 * {@code reminder.*} in {@code packages/shared/i18n/locales/{en,hi,mr}.json} ({@code {{x}}} there, {@code {x}} here). Changing one side
 * alone fails here.
 */
class ReminderWordingParityTest {

    private static final List<String> KEYS = List.of("line1", "overdue", "oldest", "closing");

    @ParameterizedTest
    @ValueSource(strings = {"en", "hi", "mr"})
    void sameKeysAndTextsAsTheSharedLocales(String language) throws Exception {
        JsonNode reminder = JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/i18n/locales/" + language + ".json"))).get("reminder");
        Properties bundle = new Properties();
        String file = "en".equals(language) ? "/notifications.properties" : "/notifications_" + language + ".properties";
        try (Reader in = new InputStreamReader(ReminderWordingParityTest.class.getResourceAsStream(file), StandardCharsets.UTF_8)) {
            bundle.load(in);
        }
        for (String key : KEYS) {
            String shared = reminder.get(key).asString().replaceAll("\\{\\{(\\w+)}}", "{$1}");
            assertThat(bundle.getProperty("reminder." + key)).as(language + " reminder." + key).isNotNull().isEqualTo(shared);
        }
    }
}
