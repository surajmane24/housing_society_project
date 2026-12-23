package com.hsp.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

/** AC-2.6: every file answer is a download that no cache keeps, whose type is not guessed, and that could run nothing if a browser opened it. */
class FileResponsesTest {

    @Test
    void aFileIsADownloadThatIsNotCachedGuessedOrRun() {
        HttpHeaders h = FileResponses.attachment(new byte[] {1, 2, 3}, "expense-2026-12-23-1.jpg", MediaType.IMAGE_JPEG).getHeaders();
        assertThat(h.getFirst("Content-Disposition")).startsWith("attachment;").contains("filename=\"expense-2026-12-23-1.jpg\"");
        assertThat(h.getContentType()).isEqualTo(MediaType.IMAGE_JPEG);
        assertThat(h.getContentLength()).isEqualTo(3);
        assertThat(h.getCacheControl()).isEqualTo("no-store");
        assertThat(h.getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(h.getFirst("Content-Security-Policy")).isEqualTo("default-src 'none'; sandbox");
        assertThat(h.getFirst("Cross-Origin-Resource-Policy")).isEqualTo("same-site");
    }

    @Test
    void receiptsAndBillsGetTheSameHeaders() {
        HttpHeaders h = FileResponses.pdf(new byte[] {1}, "Receipt-R-2026-27-000001.pdf").getHeaders();
        assertThat(h.getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(h.getFirst("Content-Security-Policy")).isEqualTo("default-src 'none'; sandbox");
        assertThat(h.getFirst("Cross-Origin-Resource-Policy")).isEqualTo("same-site");
    }

    @Test
    void aNameKeepsOnlySafeCharacters() {
        HttpHeaders h = FileResponses.attachment(new byte[0], "a\"b\r\nX-Evil: 1/../ü.pdf", MediaType.APPLICATION_PDF).getHeaders();
        assertThat(h.getFirst("Content-Disposition")).contains("filename=\"a_b__X-Evil__1_.._").doesNotContain("\n").doesNotContain("\r");
    }
}
