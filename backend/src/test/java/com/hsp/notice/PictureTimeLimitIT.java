package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.storage.internal.ImageCleaner;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.ResultActions;

/** B-084: what a person reads when the server ran out of time with his picture. The time limit is taken away for the test, so every picture ends at it. */
class PictureTimeLimitIT extends NoticeApiSupport {

    private static final String PHOTOS = "/api/v1/complaint-photos";
    private static final Map<String, String> TEXTS = Map.of("en", "Reading this picture took too long. Please try again.",
            "hi", "इस तस्वीर को पढ़ने में बहुत समय लगा। कृपया फिर कोशिश करें।", "mr", "हे चित्र वाचायला खूप वेळ लागला. कृपया पुन्हा प्रयत्न करा.");

    @Autowired ImageCleaner images;
    private Object limit;

    @BeforeEach
    void remember() {
        limit = ReflectionTestUtils.getField(images, "decodeLimit");
    }

    @AfterEach
    void theLimitIsBack() {
        ReflectionTestUtils.setField(images, "decodeLimit", limit);
    }

    private ResultActions sendTo(String address, LoggedIn who, byte[] bytes, String language) throws Exception {
        return send(who, multipart(address).file(new MockMultipartFile("file", "a.jpg", "image/jpeg", bytes)).header("Accept-Language", language));
    }

    private int tries(LoggedIn who) {
        return db.queryForObject("select count(*) from upload_attempt where member_id = ?", Integer.class, who.member().getId());
    }

    /** AC-B084.1 to .3 for a committee member with a notice and a resident with a complaint; the sixth try reads the limit (design 13.7 row 3). */
    @Test
    void aPictureThatTookTooLongSaysSo() throws Exception {
        LoggedIn a = manager();
        LoggedIn owner = person(a, "Asha Rao", Role.OWNER);
        UUID flat = flat(a);
        link(owner, flat, "OWNER", null);
        byte[] good = TestPhotos.jpeg(400, 300);
        byte[] broken = Arrays.copyOf(good, good.length / 2);
        for (Map.Entry<String, LoggedIn> at : Map.of(FILES, a, PHOTOS, owner).entrySet()) {
            LoggedIn who = at.getValue();
            ReflectionTestUtils.setField(images, "decodeLimit", Duration.ZERO);
            for (String language : List.of("en", "hi", "mr", "en", "en")) {
                refused(sendTo(at.getKey(), who, good, language), 422, "FILE_REFUSED").andExpect(jsonPath("$.reason").value("TOOK_TOO_LONG"))
                        .andExpect(jsonPath("$.detail").value(TEXTS.get(language)));
            }
            assertThat(tries(who)).as("counted like every other upload").isEqualTo(5);
            refused(sendTo(at.getKey(), who, good, "en"), 429, "RATE_LIMITED").andExpect(jsonPath("$.limit").value("heavy-picture"));
            theLimitIsBack();
        }
        // a picture that really cannot be read keeps its reason, and the same good one is taken when there is time
        LoggedIn b = manager();
        refused(sendTo(FILES, b, broken, "en"), 422, "FILE_REFUSED").andExpect(jsonPath("$.reason").value("UNREADABLE"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(TEXTS.get("en"))));
        sendTo(FILES, b, good, "en").andExpect(status().isCreated());
        assertThat(tries(b)).isEqualTo(2);
    }
}
