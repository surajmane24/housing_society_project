package com.hsp.notice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.time.DateText;
import com.hsp.notice.repository.NoticeRepository;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.data.domain.Limit;

/** B-067, AC-B067.4: the figure of the settings, in the decision and in the text. */
class NoticePublishLimitsTest {

    private static final Instant NOW = Instant.parse("2026-12-24T06:00:00Z");
    private final NoticeRepository notices = mock();

    private void normal(int published, Instant oldest) {
        when(notices.publishedAfter(eq(false), eq(NOW.minus(Duration.ofHours(24))), any(Limit.class))).thenReturn(Collections.nCopies(published, oldest));
    }

    @Test
    void theFigureOfTheSettingsDecides() {
        normal(6, NOW);
        assertThat(new NoticePublishLimits(notices, 7).room(false, NOW)).isEqualTo(new NoticePublishLimits.Room(1, null));
        assertThatThrownBy(() -> new NoticePublishLimits(notices, 6).requirePlace(false, NOW)).isInstanceOfSatisfying(HspException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.NOTICE_LIMIT));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            en | At most 7 notices in 24 hours. The next one is possible after %s.
            hi | 24 घंटे में ज़्यादा से ज़्यादा 7 नोटिस दिए जा सकते हैं। अगला %s के बाद संभव है।
            mr | 24 तासांत जास्तीत जास्त 7 नोटिसा देता येतात. पुढची %s नंतर देता येईल.
            """)
    void theTextNamesTheFigureAndTheTime(String language, String text) {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasename("messages");
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        Instant oldest = NOW.minus(Duration.ofHours(3));
        normal(7, oldest);
        assertThatThrownBy(() -> new NoticePublishLimits(notices, 7).requirePlace(false, NOW)).isInstanceOfSatisfying(HspException.class, e -> {
            assertThat(e.properties()).containsEntry("most", 7).containsEntry("retryAt", "2026-12-25T03:00:00Z");
            assertThat(messages.getMessage("error.NOTICE_LIMIT.detail", e.detailArgs(), Locale.of(language)))
                    .isEqualTo(text.formatted(DateText.dateTime(oldest.plus(Duration.ofHours(24)))));
        });
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 201})
    void aFigureThatMakesNoSenseStopsTheStart(int figure) {
        assertThatThrownBy(() -> new NoticePublishLimits(notices, figure)).hasMessageContaining("hsp.notice.normal-per-day");
        assertThat(List.of(new NoticePublishLimits(notices, 1), new NoticePublishLimits(notices, 200))).hasSize(2);
    }
}
