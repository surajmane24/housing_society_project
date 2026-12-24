package com.hsp.notice.service;

import com.hsp.notice.entity.NoticeCategory;
import java.time.LocalDate;

/**
 * What a manager typed, cleaned by {@link NoticeRules#clean}: spaces at both ends removed, line breaks as U+000A, nothing else changed.
 *
 * @param unknownCategory the category was given but is not one of the list; {@code category} is null then
 */
record NoticeContent(String title, NoticeCategory category, boolean unknownCategory, String text, LocalDate showUntil) {

    /** No title or text: this may end up in a log (design 5.4). */
    @Override
    public String toString() {
        return "NoticeContent";
    }
}
