package com.hsp.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The texts of the server for a limit that is reached, in the three bundles. */
class LimitTextsTest {

    private static Properties texts(String suffix) throws IOException {
        Properties p = new Properties();
        try (InputStreamReader in = new InputStreamReader(LimitTextsTest.class.getResourceAsStream("/messages" + suffix + ".properties"), StandardCharsets.UTF_8)) {
            p.load(in);
        }
        return p;
    }

    /** B-105, condition 2 of the design 13.3: a text says "a minute" only where the wait always is one: the queue of mails, the reminders, the places for files. */
    @ParameterizedTest
    @CsvSource({"'',a minute", "_hi,एक मिनट", "_mr,मिनिट"})
    void onlyAWaitOfOneMinuteIsCalledAMinute(String language, String minute) throws IOException {
        Properties texts = texts(language);
        List<String> named = texts.stringPropertyNames().stream().filter(k -> k.startsWith("error.") && !k.contains("EXPORT_TOOK_TOO_LONG") && !k.contains("FILE_STORAGE_UNAVAILABLE"))
                .filter(k -> texts.getProperty(k).contains(minute)).toList();
        assertThat(named).containsExactlyInAnyOrder("error.NOTIFICATIONS_BUSY.detail", "error.REMINDERS_BUSY.detail", "error.EXPORT_SERVER_BUSY.detail");
    }

    /** B-105 and B-118 (AC-B118.1), written out from the design 13.3 and 16.9. */
    @Test
    void theTextsOfTheRequestLimitAndOfAnAddressChange() throws IOException {
        assertThat(texts("")).containsEntry("error.RATE_LIMITED.requests", "Too many requests. Please wait and try again later.")
                .containsEntry("error.RATE_LIMITED.account-mail", "No more address changes can be made today. Nothing was changed. Please try again tomorrow.");
        assertThat(texts("_hi")).containsEntry("error.RATE_LIMITED.requests", "बहुत ज़्यादा अनुरोध। कृपया कुछ देर बाद फिर कोशिश करें।").containsEntry("error.RATE_LIMITED.account-mail", "आज और पता नहीं बदला जा सकता। कुछ भी नहीं बदला गया। कृपया कल फिर कोशिश करें।");
        assertThat(texts("_mr")).containsEntry("error.RATE_LIMITED.requests", "खूप जास्त विनंत्या. कृपया थोड्या वेळाने पुन्हा प्रयत्न करा.").containsEntry("error.RATE_LIMITED.account-mail", "आज आणखी पत्ते बदलता येत नाहीत. काहीही बदललेले नाही. कृपया उद्या पुन्हा प्रयत्न करा.");
    }

    /** B-077 (AC-B077.3): the numbers may change, so the texts name none. */
    @ParameterizedTest
    @ValueSource(strings = {"", "_hi", "_mr"})
    void aFullComplaintNamesNoNumber(String language) throws IOException {
        for (String code : new String[] {"COMPLAINT_COMMENT_LIMIT", "COMPLAINT_PHOTO_LIMIT"}) {
            assertThat(texts(language).getProperty("error." + code + ".detail")).as(code).isNotBlank().doesNotContainPattern("\\p{Nd}");
        }
    }

    /** B-072 (AC-B072.4), written out from the requirements. */
    @Test
    void aRefusedPhotoOfAComplaintNamesNoPdf() throws IOException {
        for (var text : Map.of("", "Use a photo (JPEG or PNG) that opens without a problem.", "_hi", "ऐसी फ़ोटो (JPEG या PNG) चुनें जो ठीक से खुलती हो।", "_mr",
                "नीट उघडणारा फोटो (JPEG किंवा PNG) निवडा.").entrySet()) {
            assertThat(texts(text.getKey()).getProperty("error.FILE_REFUSED.photoOnly")).isEqualTo(text.getValue());
        }
    }
}
