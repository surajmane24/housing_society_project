package com.hsp.notice.controller;

import com.hsp.common.web.RequestBodyLimit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The largest JSON body of a notice (AC-13.5): a larger one is refused before it is read. An honest one fits: 5,000 emoji written as JSON
 * escapes are about 60 KB, 5,000 Devanagari characters about 15 KB.
 */
@Configuration
class NoticeRequestLimits {

    static final long MAX_BYTES = 64 * 1024;

    /** The pattern matches {@code /api/v1/notices} itself too. */
    @Bean
    RequestBodyLimit noticeBodyLimit() {
        return new RequestBodyLimit("/api/v1/notices/**", MAX_BYTES);
    }
}
