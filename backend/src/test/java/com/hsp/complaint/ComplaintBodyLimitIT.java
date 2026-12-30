package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** AC-15.4: a body over 32 KB is refused before anything else is looked at; an honest text in any script fits. */
class ComplaintBodyLimitIT extends ComplaintApiSupport {

    @Test
    void aLargeBodyIsRefusedFirst() throws Exception {
        LoggedIn handler = handler();
        LoggedIn notLinked = person(handler, "Not linked", Role.OWNER);
        String large = "{\"title\":\"" + "x".repeat(33 * 1024) + "\"}";
        // the addresses under these paths come with slices 2 and 3 and are limited already
        for (MockHttpServletRequestBuilder request : List.of(post(MINE), post(MINE + "/" + UUID.randomUUID() + "/comments"), post(ALL + "/" + UUID.randomUUID() + "/entries"),
                put(ALL + "/" + UUID.randomUUID() + "/assignee"))) {
            Instant start = Instant.now();
            refused(send(notLinked, request.contentType(MediaType.APPLICATION_JSON).content(large)), 413, "REQUEST_TOO_LARGE");
            assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(1));
        }
    }

    @Test
    void theLongestHonestTextsFit() throws Exception {
        LoggedIn me = owner(handler(), "Ramesh Kulkarni");
        for (String letter : List.of("\u0915", "\uD83D\uDE00")) {
            // the way a careful client may write it: every character as an escape
            String text = letter.chars().mapToObj(c -> String.format("\\u%04x", c)).collect(Collectors.joining());
            String json = "{\"category\":\"OTHER\",\"about\":\"COMMON_AREA\",\"title\":\"" + text.repeat(120) + "\",\"place\":\"" + text.repeat(80) + "\",\"description\":\"" + text.repeat(2000) + "\",\"photoIds\":[\""
                    + String.join("\",\"", photo(me), photo(me), photo(me)) + "\"]}";
            String id = read(send(me, post(MINE).header("Idempotency-Key", UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isCreated()), "$.id");
            assertThat(db.queryForObject("select description from complaint where id = ?::uuid", String.class, id)).isEqualTo(letter.repeat(2000));
        }
    }
}
