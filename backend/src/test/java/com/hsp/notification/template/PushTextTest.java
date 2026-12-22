package com.hsp.notification.template;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** AC-2.5: push title at most 65, body at most 240 code points, cut at a word end with "…". */
class PushTextTest {

    @Test
    void shortTextStays() {
        assertThat(PushText.cut("Dues reminder: A-101", PushText.TITLE_MAX)).isEqualTo("Dues reminder: A-101");
        String exact = "x".repeat(PushText.BODY_MAX);
        assertThat(PushText.cut(exact, PushText.BODY_MAX)).isEqualTo(exact);
    }

    @Test
    void longTextIsCutAtAWordEndWithAnEllipsis() {
        String text = "word ".repeat(30).trim();
        String cut = PushText.cut(text, PushText.TITLE_MAX);
        assertThat(cut.codePointCount(0, cut.length())).isLessThanOrEqualTo(PushText.TITLE_MAX);
        assertThat(cut).endsWith("word…");
    }

    @Test
    void oneLongWordIsCutHardAndDevanagariCountsCodePoints() {
        String cut = PushText.cut("y".repeat(300), PushText.BODY_MAX);
        assertThat(cut).hasSize(PushText.BODY_MAX).endsWith("…");
        String hindi = "क".repeat(100);
        String h = PushText.cut(hindi, PushText.TITLE_MAX);
        assertThat(h.codePointCount(0, h.length())).isEqualTo(PushText.TITLE_MAX);
    }
}
