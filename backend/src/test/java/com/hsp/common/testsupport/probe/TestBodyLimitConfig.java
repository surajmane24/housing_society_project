package com.hsp.common.testsupport.probe;

import com.hsp.common.web.RequestBodyLimit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Test classpath only: a body limit of 1 KB on two paths that only {@code RequestBodyLimitIT} uses. */
@Configuration
public class TestBodyLimitConfig {

    @Bean
    RequestBodyLimit probeBodyLimit() {
        return new RequestBodyLimit("/api/v1/_test/limited", 1024);
    }

    /** A path that needs a login (the {@code _test} paths are open in tests). */
    @Bean
    RequestBodyLimit probeBodyLimitBehindLogin() {
        return new RequestBodyLimit("/api/v1/_probe/limited", 1024);
    }
}
