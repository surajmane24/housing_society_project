package com.hsp.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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
