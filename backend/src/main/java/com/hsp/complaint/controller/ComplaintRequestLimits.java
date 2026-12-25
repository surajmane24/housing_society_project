package com.hsp.complaint.controller;

import com.hsp.common.web.RequestBodyLimit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The largest JSON body of the two families of complaint addresses (AC-15.4): a larger one is refused before it is read. An honest one fits: 2,000 emoji written
 * as JSON escapes are 24 KB, 2,000 Devanagari characters 12 KB. Both patterns match the address without anything behind it too.
 */
@Configuration
class ComplaintRequestLimits {

    static final long MAX_BYTES = 32 * 1024;

    @Bean
    RequestBodyLimit myComplaintsBodyLimit() {
        return new RequestBodyLimit("/api/v1/my-complaints/**", MAX_BYTES);
    }

    @Bean
    RequestBodyLimit complaintsBodyLimit() {
        return new RequestBodyLimit("/api/v1/complaints/**", MAX_BYTES);
    }
}
