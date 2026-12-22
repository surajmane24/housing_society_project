package com.hsp.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Properties;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * B-002, F-003 AC-13.2 / AC-13.3: the Hindi and Marathi server texts that are LOADED (classpath {@code messages_hi.properties} and
 * {@code messages_mr.properties}, approved by the product owner on 2026-12-17) have every key of {@code messages.properties} and
 * the same placeholders in every text. F-010: the same for the notification Templates ({@code notifications*.properties}, Q11 drafts).
 */
class I18nTranslationsTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[A-Za-z0-9]+}");

    private static Properties onClasspath(String name) throws IOException {
        try (InputStream in = I18nTranslationsTest.class.getResourceAsStream("/" + name)) {
            assertThat(in).as(name + " is on the classpath").isNotNull();
            Properties p = new Properties();
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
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
    @CsvSource({"messages,hi", "messages,mr", "notifications,hi", "notifications,mr"})
    void theLoadedFileHasEveryKeyOfTheEnglishFileAndNoOtherKey(String basename, String language) throws IOException {
        Properties loaded = onClasspath(basename + "_" + language + ".properties");
        Properties en = onClasspath(basename + ".properties");
        assertThat(loaded.stringPropertyNames()).containsExactlyInAnyOrderElementsOf(en.stringPropertyNames());
    }

    @ParameterizedTest
    @CsvSource({"messages,hi", "messages,mr", "notifications,hi", "notifications,mr"})
    void theLoadedFileKeepsThePlaceholdersAndIsInDevanagari(String basename, String language) throws IOException {
        Properties loaded = onClasspath(basename + "_" + language + ".properties");
        Properties en = onClasspath(basename + ".properties");
        Map<String, String> different = en.stringPropertyNames().stream()
                .filter(k -> !placeholders(loaded.getProperty(k)).equals(placeholders(en.getProperty(k))))
                .collect(Collectors.toMap(k -> k, loaded::getProperty));
        assertThat(different).isEmpty();
        // F-010: a ".lines" value lists line keys, not words: it is the same in every language and is not counted as text
        Map<String, String> changedLines = en.stringPropertyNames().stream().filter(k -> k.endsWith(".lines"))
                .filter(k -> !en.getProperty(k).equals(loaded.getProperty(k))).collect(Collectors.toMap(k -> k, loaded::getProperty));
        assertThat(changedLines).isEmpty();
        long texts = loaded.stringPropertyNames().stream().filter(k -> !k.endsWith(".lines")).count();
        long devanagari = loaded.stringPropertyNames().stream().filter(k -> !k.endsWith(".lines"))
                .filter(k -> loaded.getProperty(k).codePoints().anyMatch(c -> c >= 0x0900 && c <= 0x097F))
                .count();
        assertThat(devanagari).isGreaterThan((long) (texts * 0.95));
    }
}
