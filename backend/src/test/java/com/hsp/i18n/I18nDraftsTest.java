package com.hsp.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * B-002, F-003 AC-13.2 / AC-13.3: the Hindi and Marathi drafts of the server texts ({@code src/main/i18n-drafts}) have every key of
 * {@code messages.properties} with the same placeholders, and they are not on the classpath, so the server answers in English
 * until the product owner approves them.
 */
class I18nDraftsTest {

    private static final Path DRAFTS = Path.of("src", "main", "i18n-drafts");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[A-Za-z0-9]+}");

    private static Properties load(Path file) throws IOException {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            p.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    private static Properties english() throws IOException {
        try (InputStream in = I18nDraftsTest.class.getResourceAsStream("/messages.properties")) {
            Properties p = new Properties();
            p.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
            return p;
        }
    }

    private static String placeholders(String text) {
        Matcher m = PLACEHOLDER.matcher(text);
        TreeSet<String> found = new TreeSet<>();
        while (m.find()) {
            found.add(m.group());
        }
        return String.join(",", found);
    }

    @ParameterizedTest
    @ValueSource(strings = {"hi", "mr"})
    void aDraftHasEveryKeyOfTheEnglishFileAndNoOtherKey(String language) throws IOException {
        Properties draft = load(DRAFTS.resolve("messages_" + language + ".properties"));
        Properties en = english();
        assertThat(draft.stringPropertyNames()).containsExactlyInAnyOrderElementsOf(en.stringPropertyNames());
    }

    @ParameterizedTest
    @ValueSource(strings = {"hi", "mr"})
    void aDraftKeepsThePlaceholdersAndIsInDevanagari(String language) throws IOException {
        Properties draft = load(DRAFTS.resolve("messages_" + language + ".properties"));
        Properties en = english();
        Map<String, String> different = en.stringPropertyNames().stream()
                .filter(k -> !placeholders(draft.getProperty(k)).equals(placeholders(en.getProperty(k))))
                .collect(Collectors.toMap(k -> k, draft::getProperty));
        assertThat(different).isEmpty();
        long devanagari = draft.stringPropertyNames().stream().filter(k -> draft.getProperty(k).codePoints().anyMatch(c -> c >= 0x0900 && c <= 0x097F)).count();
        assertThat(devanagari).isGreaterThan((long) (draft.size() * 0.95));
    }

    @Test
    void theDraftsAreNotOnTheClasspathSoTheyAreNotLoaded() {
        assertThat(I18nDraftsTest.class.getResource("/messages_hi.properties")).isNotNull(); // the approved F-002 lines only
        assertThat(I18nDraftsTest.class.getResource("/i18n-drafts")).isNull();
        assertThat(I18nDraftsTest.class.getResource("/messages_hi_draft.properties")).isNull();
        try {
            Properties approved = load(Path.of("src", "main", "resources", "messages_hi.properties"));
            assertThat(approved.size()).isLessThan(15);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
